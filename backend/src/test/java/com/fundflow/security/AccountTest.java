package com.fundflow.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import com.fundflow.support.IntegrationTest;
import com.fundflow.support.Race;
import com.fundflow.support.TestData;
import jakarta.servlet.http.Cookie;
import java.util.Collections;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Account recovery and sign-in with shared PostgreSQL sessions. */
@IntegrationTest
@TestPropertySource(properties = {"GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET="})
class AccountTest {
    static final String EMAIL = "an@example.com";
    static final String AUTH = "/api/v1/auth/";
    @Autowired MockMvc mvc;
    @Autowired TestData data;
    @Autowired JdbcClient db;
    @Autowired AuthService auth;
    @Autowired GoogleAccountService google;

    @BeforeEach
    void register() {
        data.clear();
        auth.registerInvestor(EMAIL, "old password");
    }

    Cookie login(String password, int expected) throws Exception {
        return mvc.perform(post(AUTH + "login").with(csrf()).param("email", EMAIL).param("password", password))
                .andExpect(status().is(expected)).andReturn().getResponse().getCookie("SESSION");
    }

    String forgot(String email) throws Exception {
        return mvc.perform(post(AUTH + "password/forgot").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    String code() {
        String body = db.sql("SELECT body FROM outbox_message ORDER BY id DESC LIMIT 1").query(String.class).single();
        var matcher = Pattern.compile("[0-9]{6}").matcher(body);
        assertThat(matcher.find()).isTrue();
        return matcher.group();
    }

    ResultActions reset(String code) throws Exception {
        return mvc.perform(post(AUTH + "password/reset").with(csrf()).contentType("application/json").content("""
                {"email":"an@example.com","code":"%s","newPassword":"new password"}
                """.formatted(code)));
    }

    String refused(String code) throws Exception {
        reset(code).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CODE"))
                .andExpect(jsonPath("$.msg").value("The code is wrong or has expired"));
        return "refused";
    }

    @Test
    void onlyTheCorrectResetCodeUnlocksTheAccountAtEveryAddress() throws Exception {
        for (int i = 0; i < 10; i++) {
            login("wrong", 401);
        }
        login("old password", 429);
        db.sql("""
                INSERT INTO login_attempts VALUES ('192.0.2.2', ?, 10, now() + interval '15 minutes')
                """).param(EMAIL).update();

        forgot(EMAIL);
        String code = code();
        refused(code.equals("000000") ? "111111" : "000000");
        login("old password", 429);
        assertThat(db.sql("SELECT count(*) FROM login_attempts").query(Integer.class).single()).isEqualTo(2);

        reset(code).andExpect(status().isOk());
        assertThat(db.sql("SELECT count(*) FROM login_attempts").query(Integer.class).single()).isZero();
        login("new password", 200);
    }

    @Test
    void resettingOnceEndsTheOldSession() throws Exception {
        Cookie old = login("old password", 200);
        forgot(EMAIL);
        String code = code();
        reset(code).andExpect(status().isOk());
        refused(code);
        login("old password", 401);
        login("new password", 200);
        mvc.perform(get(AUTH + "me").cookie(old)).andExpect(status().isUnauthorized());
    }

    @Test
    void unknownEmailAndConcurrentRequestsHaveTheSameAnswerAndOnlyOneMail() throws Exception {
        String answer = forgot("missing@example.com");
        assertThat(db.sql("SELECT count(*) FROM outbox_message").query(Integer.class).single()).isZero();
        assertThat(Race.run(Collections.nCopies(4, () -> forgot(EMAIL)))).containsOnly(answer);
        assertThat(db.sql("SELECT count(*) FROM outbox_message").query(Integer.class).single()).isOne();
        db.sql("UPDATE password_reset SET sent_at = now() - interval '10 minutes'").update();
        refused(code());
    }

    @Test
    void resendingPreservesGuessesAndParallelFailuresStopAtFive() throws Exception {
        forgot(EMAIL);
        refused(code().equals("000000") ? "111111" : "000000");
        db.sql("UPDATE password_reset SET sent_at = now() - interval '61 seconds'").update();
        forgot(EMAIL);
        assertThat(db.sql("SELECT count(*) FROM outbox_message").query(Integer.class).single()).isEqualTo(2);
        assertThat(failures()).isOne();
        String right = code();
        String wrong = right.equals("000000") ? "111111" : "000000";
        Race.run(Collections.nCopies(8, () -> refused(wrong)));
        assertThat(failures()).isEqualTo(5);
        refused(right);
        db.sql("UPDATE password_reset SET failures = ARRAY[1,2,3,4,5]::bigint[]").update();
        reset(right).andExpect(status().isOk());
    }

    int failures() {
        return db.sql("SELECT cardinality(failures) FROM password_reset").query(Integer.class).single();
    }

    ResultActions change(Cookie session, String current) throws Exception {
        return mvc.perform(post(AUTH + "password/change").cookie(session).with(csrf())
                .contentType("application/json").content("""
                        {"currentPassword":"%s","newPassword":"new password"}
                        """.formatted(current)));
    }

    @Test
    void changingRequiresTheCurrentPasswordAndKeepsOnlyThisSession() throws Exception {
        Cookie current = login("old password", 200);
        Cookie other = login("old password", 200);
        change(current, "wrong").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("Your current password is wrong"));
        change(current, "old password").andExpect(status().isOk());
        mvc.perform(get(AUTH + "me").cookie(current)).andExpect(status().isOk());
        mvc.perform(get(AUTH + "me").cookie(other)).andExpect(status().isUnauthorized());
        login("new password", 200);
    }

    @Test
    void emptyCredentialsDisableGoogle() throws Exception {
        mvc.perform(get(AUTH + "providers")).andExpect(jsonPath("$.data.google").value(false));
        mvc.perform(get(AUTH + "oauth2/google")).andExpect(status().is3xxRedirection());
    }

    @Test
    void onlyVerifiedNewAddressesCreateAccountsAndSubjectsIdentifyReturningUsers() throws Exception {
        assertThatThrownBy(() -> google.login("first", EMAIL, true))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EMAIL_TAKEN));
        String email = "new@example.com";
        assertThatThrownBy(() -> google.login("first", email, false)).isInstanceOf(BusinessException.class);
        CurrentUser user = google.login("first", email, true);
        assertThat(user.role()).isEqualTo(Role.INVESTOR);
        assertThat(user.getPassword()).isNull();
        db.sql("UPDATE app_user SET role = 'COMPLIANCE' WHERE google_subject = 'first'").update();
        CurrentUser returning = google.login("first", EMAIL, true);
        assertThat(returning.id()).isEqualTo(user.id());
        assertThat(returning.role()).isEqualTo(Role.COMPLIANCE);
        mvc.perform(post(AUTH + "login").with(csrf()).param("email", email).param("password", "wrong"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.msg").value("Wrong email or password"));
    }
}
