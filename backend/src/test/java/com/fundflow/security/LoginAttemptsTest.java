package com.fundflow.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundflow.support.IntegrationTest;
import com.fundflow.support.TestData;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class LoginAttemptsTest {

    private static final String EMAIL = "an@example.com";
    private static final String IP = "192.0.2.1";
    private static final String PASSWORD = "correct horse";

    @Autowired MockMvc mvc;
    @Autowired TestData data;
    @Autowired AuthService users;
    @Autowired LoginAttempts attempts;
    @Autowired JdbcClient db;
    @MockitoSpyBean PasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        data.clear();
        users.registerInvestor(EMAIL, PASSWORD);
    }

    private ResultActions login(String address, String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").with(csrf())
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .param("email", email).param("password", password));
    }

    private void exhaust(String email) throws Exception {
        for (int i = 0; i < 10; i++) {
            login(IP, email, "wrong").andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.msg").value("Wrong email or password"));
        }
        login(IP, email, "wrong").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
    }

    @Test
    void onlyTheSameAddressAndNormalisedEmailAreBlocked() throws Exception {
        users.registerInvestor("other@example.com", PASSWORD);
        exhaust(" An@Example.com ");
        login(IP, EMAIL, PASSWORD).andExpect(status().isTooManyRequests());
        login("192.0.2.2", EMAIL, PASSWORD).andExpect(status().isOk());
        login(IP, "other@example.com", PASSWORD).andExpect(status().isOk());
        verify(encoder, times(2)).matches(eq(PASSWORD), anyString());
    }

    @Test
    void unknownEmailsHaveTheSameLimit() throws Exception {
        exhaust("unknown@example.com");
        login(IP, "a".repeat(500), "wrong").andExpect(status().isUnauthorized());
    }

    @Test
    void successAndExpiryEachStartANewWindow() throws Exception {
        login(IP, EMAIL, "wrong").andExpect(status().isUnauthorized());
        login(IP, EMAIL, PASSWORD).andExpect(status().isOk());
        exhaust(EMAIL);
        db.sql("UPDATE login_attempts SET expires_at = now() - interval '1 minute'").update();
        login(IP, EMAIL, PASSWORD).andExpect(status().isOk());
        assertThat(db.sql("SELECT count(*) FROM login_attempts").query(Integer.class).single()).isZero();
    }

    @Test
    void onlyTenParallelGuessesReachThePasswordCheck() throws Exception {
        parallelGuesses(IP);
    }

    @Test
    void expiredPairsRestartIndependentlyBeforeCleanup() throws Exception {
        String[] addresses = {IP, "192.0.2.2", "192.0.2.3"};
        for (String address : addresses) {
            db.sql("INSERT INTO login_attempts VALUES (?, ?, 10, now() - interval '1 minute')")
                    .params(address, EMAIL).update();
        }
        parallelGuesses(addresses);
        assertThat(db.sql("SELECT count(*) FROM login_attempts WHERE attempts = 10 AND expires_at > now()")
                .query(Integer.class).single()).isEqualTo(addresses.length);
    }

    @Test
    void cleanupKeepsUnexpiredAttempts() {
        attempts.reserve(IP, EMAIL);
        db.sql("INSERT INTO login_attempts VALUES ('192.0.2.2', ?, 10, now() - interval '1 minute')")
                .param(EMAIL).update();
        attempts.deleteExpired();
        assertThat(db.sql("SELECT address FROM login_attempts").query(String.class).list()).containsExactly(IP);
    }

    private void parallelGuesses(String... addresses) throws Exception {
        var start = new CountDownLatch(1);
        var guesses = new ArrayList<Future<Integer>>();
        try (var pool = Executors.newFixedThreadPool(30)) {
            for (int i = 0; i < 30; i++) {
                for (String address : addresses) {
                    guesses.add(pool.submit(() -> {
                        start.await();
                        return login(address, EMAIL, "wrong-" + address).andReturn().getResponse().getStatus();
                    }));
                }
            }
            start.countDown();
            var statuses = new ArrayList<Integer>();
            for (var guess : guesses) {
                statuses.add(guess.get());
            }
            assertThat(statuses).containsOnly(401, 429);
            assertThat(statuses.stream().filter(status -> status == 401).count()).isEqualTo(10L * addresses.length);
            for (String address : addresses) {
                verify(encoder, times(10)).matches(eq("wrong-" + address), anyString());
            }
        }
    }
}
