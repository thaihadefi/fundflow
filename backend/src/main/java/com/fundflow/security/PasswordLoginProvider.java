package com.fundflow.security;

import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

class PasswordLoginProvider extends DaoAuthenticationProvider {

    private final LoginAttempts attempts;

    PasswordLoginProvider(AuthService users, PasswordEncoder encoder, LoginAttempts attempts) {
        super(users);
        setPasswordEncoder(encoder);
        this.attempts = attempts;
    }

    @Override
    public Authentication authenticate(Authentication request) {
        String address = ((WebAuthenticationDetails) request.getDetails()).getRemoteAddress();
        String email = AuthService.normalise(request.getName());
        // Reserve a place even for unknown accounts, before Spring runs bcrypt.
        if (!attempts.reserve(address, email)) {
            throw new TooManyAttempts();
        }
        Authentication result = super.authenticate(request);
        attempts.clear(address, email);
        return result;
    }

    static class TooManyAttempts extends AuthenticationException {
        TooManyAttempts() {
            super("Too many login attempts. Try again in 15 minutes.");
        }
    }
}
