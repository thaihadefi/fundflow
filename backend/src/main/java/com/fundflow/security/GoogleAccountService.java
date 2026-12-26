package com.fundflow.security;

import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/** Google identifies an account by its stable subject, even when its email changes. */
@Service
class GoogleAccountService {
    private final AppUserRepository users;

    GoogleAccountService(AppUserRepository users) {
        this.users = users;
    }

    CurrentUser login(String subject, String email, boolean verified) {
        AppUser known = users.findByGoogleSubject(subject).orElse(null);
        if (known != null) {
            return new CurrentUser(known);
        }
        if (!verified || email == null || email.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Google email is not verified");
        }
        // Registration does not verify email. Linking could share the account with an impostor.
        AppUser investor = new AppUser(AuthService.normalise(email), null, Role.INVESTOR);
        investor.setGoogleSubject(subject);
        try {
            return new CurrentUser(users.saveAndFlush(investor));
        } catch (DataIntegrityViolationException conflict) {
            // Another first login for this subject may have won the race.
            return users.findByGoogleSubject(subject).map(CurrentUser::new)
                    .orElseThrow(() -> new BusinessException(ErrorCode.EMAIL_TAKEN, "Email already registered"));
        }
    }
}
