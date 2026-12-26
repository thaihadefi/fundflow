package com.fundflow.security;

import com.fundflow.common.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Login and logout are handled by Spring Security filters; see {@link SecurityConfig}. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            String password) {
    }

    public record UserResponse(UUID id, String email, Role role) {
        static UserResponse from(CurrentUser user) {
            return new UserResponse(user.id(), user.getUsername(), user.role());
        }
    }

    private final AuthService authService;

    private final GoogleLogin google;

    public AuthController(AuthService authService, GoogleLogin google) {
        this.google = google;
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(UserResponse.from(authService.registerInvestor(request.email(), request.password())));
    }

    record Providers(boolean google) {}

    @GetMapping("/providers")
    ApiResponse<Providers> providers() {
        return ApiResponse.ok(new Providers(google.enabled()));
    }

    /** Reached only when Google sign-in is not configured; otherwise a Spring Security filter answers first. */
    @GetMapping({"/oauth2/google", "/oauth2/callback/google"})
    void googleIsOff(HttpServletResponse response) throws IOException {
        response.sendRedirect("/?loginError=google");
    }

    @GetMapping("/me")
    ApiResponse<UserResponse> me(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(UserResponse.from(user));
    }
}
