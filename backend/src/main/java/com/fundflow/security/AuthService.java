package com.fundflow.security;

import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Registration, and looking up accounts for Spring Security's login. */
@Service
public class AuthService implements UserDetailsService {

    private static final int BCRYPT_MAX_BYTES = 72;

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public AuthService(AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /** Public registration only creates investors; staff accounts are never self-service. */
    public CurrentUser registerInvestor(String email, String password) {
        AppUser user = new AppUser(normalise(email), hashPassword(password), Role.INVESTOR);
        try {
            return new CurrentUser(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException e) {
            // The UNIQUE constraint decides, so two registrations at once cannot both pass.
            throw new BusinessException(ErrorCode.EMAIL_TAKEN, "This email is already registered");
        }
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(normalise(email))
                .filter(user -> user.getPasswordHash() != null)
                .map(CurrentUser::new)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
    }

    String hashPassword(String password) {
        if (password == null || password.length() < 8) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Password must have at least 8 characters");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Password is too long");
        }
        return passwordEncoder.encode(password);
    }

    static String normalise(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
}
