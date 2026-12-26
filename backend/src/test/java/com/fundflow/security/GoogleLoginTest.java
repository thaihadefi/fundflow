package com.fundflow.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundflow.support.IntegrationTest;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Building the authorization redirect does not contact Google. */
@IntegrationTest
@TestPropertySource(properties = {"GOOGLE_CLIENT_ID=test", "GOOGLE_CLIENT_SECRET=test"})
class GoogleLoginTest {
    @Autowired MockMvc mvc;

    @Test
    void redirectUsesThePublicHostAndPort() throws Exception {
        String location = mvc.perform(get("http://localhost:8088/api/v1/auth/oauth2/google"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(URLDecoder.decode(location, StandardCharsets.UTF_8))
                .startsWith("https://accounts.google.com/")
                .contains("redirect_uri=http://localhost:8088/api/v1/auth/oauth2/callback/google");
    }
}
