package com.fundflow.security;

import com.fundflow.common.ApiResponse;
import com.fundflow.common.ErrorCode;
import com.fundflow.security.AuthController.UserResponse;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

/**
 * Login, logout and CSRF. This class only decides who is logged in; which role may call an endpoint
 * is written on the controllers with {@code @PreAuthorize}.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JsonMapper json;

    public SecurityConfig(JsonMapper json) {
        this.json = json;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, GoogleLogin google, AuthService users,
            PasswordEncoder encoder, LoginAttempts attempts) throws Exception {
        // Do not retry failed logins through the default provider, which has no attempt limit.
        http.getSharedObject(AuthenticationManagerBuilder.class).parentAuthenticationManager(null);
        google.configure(http);
        return http
                .authenticationProvider(new PasswordLoginProvider(users, encoder, attempts))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register",
                                "/api/v1/auth/password/forgot", "/api/v1/auth/password/reset").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/api/v1/auth/providers",
                                "/api/v1/auth/oauth2/google", "/api/v1/auth/oauth2/callback/google").permitAll()
                        .anyRequest().authenticated())
                // The browser sends the session cookie by itself, so writes also need a CSRF token.
                // spa() puts the token in the XSRF-TOKEN cookie; the client echoes it in X-XSRF-TOKEN.
                .csrf(CsrfConfigurer::spa)
                // Form login also changes the session ID, which prevents session fixation.
                .formLogin(form -> form
                        .loginProcessingUrl("/api/v1/auth/login")
                        .usernameParameter("email")
                        .successHandler((request, response, authentication) -> write(response, 200,
                                ApiResponse.ok(UserResponse.from((CurrentUser) authentication.getPrincipal()))))
                        .failureHandler((request, response, e) -> {
                            if (e instanceof PasswordLoginProvider.TooManyAttempts) {
                                writeError(response, ErrorCode.TOO_MANY_ATTEMPTS, e.getMessage());
                            } else {
                                writeError(response, ErrorCode.UNAUTHENTICATED, "Wrong email or password");
                            }
                        })
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/api/v1/auth/logout")
                        .logoutSuccessHandler((request, response, authentication) ->
                                write(response, 200, ApiResponse.ok(null))))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, e) ->
                                writeError(response, ErrorCode.UNAUTHENTICATED, "Please log in"))
                        .accessDeniedHandler((request, response, e) ->
                                writeError(response, ErrorCode.FORBIDDEN, "Not allowed, or the CSRF token is missing")))
                .build();
    }

    @Bean
    static PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    private void writeError(HttpServletResponse response, ErrorCode code, String message) throws IOException {
        write(response, code.status().value(), ApiResponse.error(code, message));
    }

    private void write(HttpServletResponse response, int status, ApiResponse<?> body) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(json.writeValueAsString(body));
    }
}
