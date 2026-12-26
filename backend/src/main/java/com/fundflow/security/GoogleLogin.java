package com.fundflow.security;

import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;

/** Configure Google's OpenID Connect flow only when both settings are present. */
@Component
class GoogleLogin {
    private final HttpSessionOAuth2AuthorizedClientRepository clients = new HttpSessionOAuth2AuthorizedClientRepository();
    private final GoogleAccountService accounts;
    private final String id;
    private final String secret;

    GoogleLogin(GoogleAccountService accounts, @Value("${GOOGLE_CLIENT_ID:}") String id,
            @Value("${GOOGLE_CLIENT_SECRET:}") String secret) {
        this.accounts = accounts;
        this.id = id;
        this.secret = secret;
    }

    boolean enabled() {
        return !id.isBlank() && !secret.isBlank();
    }

    void configure(HttpSecurity http) throws Exception {
        if (!enabled()) {
            return;
        }
        var google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(id).clientSecret(secret)
                .redirectUri("{baseUrl}/api/v1/auth/oauth2/callback/google").build();
        http.oauth2Login(login -> login
                .authorizedClientRepository(clients)
                .clientRegistrationRepository(new InMemoryClientRegistrationRepository(google))
                .authorizationEndpoint(endpoint -> endpoint.baseUri("/api/v1/auth/oauth2"))
                .redirectionEndpoint(endpoint -> endpoint.baseUri("/api/v1/auth/oauth2/callback/*"))
                .successHandler(this::signedIn)
                .failureHandler((request, response, error) -> response.sendRedirect("/?loginError=google")));
    }

    private void signedIn(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        // Spring has verified the ID token and rotated the session ID. Keep only our local principal.
        OidcUser google = (OidcUser) authentication.getPrincipal();
        clients.removeAuthorizedClient("google", authentication, request, response);
        SecurityContextHolder.clearContext();
        var repository = new HttpSessionSecurityContextRepository();
        repository.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
        try {
            CurrentUser user = accounts.login(google.getSubject(), google.getEmail(),
                    Boolean.TRUE.equals(google.getEmailVerified()));
            user.eraseCredentials();
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
            SecurityContextHolder.setContext(context);
            repository.saveContext(context, request, response);
            response.sendRedirect("/");
        } catch (BusinessException e) {
            response.sendRedirect(e.code() == ErrorCode.EMAIL_TAKEN ? "/?loginError=email_taken" : "/?loginError=google");
        }
    }
}
