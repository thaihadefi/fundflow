package com.fundflow.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundflow.support.IntegrationTest;
import com.fundflow.support.TestData;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class AuthApiTest {

    private static final String ACCOUNT = "{\"email\": \"An@Example.com\", \"password\": \"correct horse\"}";

    @Autowired MockMvc mvc;
    @Autowired TestData data;

    @BeforeEach
    void clear() {
        data.clear();
    }

    private void register(String json, int expectedStatus) throws Exception {
        mvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(expectedStatus));
    }

    private Cookie login() throws Exception {
        return mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .param("email", "an@example.com").param("password", "correct horse"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("INVESTOR"))
                .andReturn().getResponse().getCookie("SESSION");
    }

    @Test
    void registerLoginAndLogout() throws Exception {
        register(ACCOUNT, 201);
        Cookie session = login();
        mvc.perform(get("/api/v1/auth/me").cookie(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value("an@example.com"));

        mvc.perform(post("/api/v1/auth/logout").cookie(session).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/me").cookie(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void sameEmailInDifferentCaseIsRefused() throws Exception {
        register(ACCOUNT, 201);
        register(ACCOUNT.toLowerCase(), 409);
    }

    @Test
    void registrationCannotChooseARole() throws Exception {
        register("{\"email\": \"an@example.com\", \"password\": \"correct horse\", \"role\": \"FUND_MANAGER\"}", 201);
        login();
    }

    @Test
    void wrongPasswordAndUnknownUserLookTheSame() throws Exception {
        register(ACCOUNT, 201);
        for (String email : new String[] {"an@example.com", "nobody@example.com"}) {
            mvc.perform(post("/api/v1/auth/login").with(csrf()).param("email", email).param("password", "wrong"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.msg").value("Wrong email or password"));
        }
    }

    @Test
    void writesNeedACsrfTokenAndReadsNeedALogin() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(ACCOUNT))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/funds")).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidInputIsRefused() throws Exception {
        register("{\"email\": \"not-an-email\", \"password\": \"correct horse\"}", 400);
        register("{\"email\": \"an@example.com\", \"password\": \"short\"}", 400);
        register("{\"email\": \"an@example.com\", \"password\": \"" + "ế".repeat(30) + "\"}", 400);
        register("not json", 400);
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
