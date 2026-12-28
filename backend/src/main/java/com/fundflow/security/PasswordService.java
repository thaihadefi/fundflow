package com.fundflow.security;

import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import com.fundflow.notification.NotificationService;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Forgotten and changed passwords. Every method first locks the account row in PostgreSQL, so
 * requests for the same account run one after the other, on whichever instance they arrive.
 */
@Service
public class PasswordService {

    private final SecureRandom random = new SecureRandom();
    private final AppUserRepository users;
    private final PasswordResetRepository resets;
    private final AuthService auth;
    private final PasswordEncoder encoder;
    private final NotificationService mail;
    private final FindByIndexNameSessionRepository<?> sessions;
    private final LoginAttempts attempts;
    private final String dummyHash;

    PasswordService(AppUserRepository users, PasswordResetRepository resets, AuthService auth,
            PasswordEncoder encoder, NotificationService mail, FindByIndexNameSessionRepository<?> sessions,
            LoginAttempts attempts) {
        this.users = users;
        this.resets = resets;
        this.auth = auth;
        this.encoder = encoder;
        this.mail = mail;
        this.sessions = sessions;
        this.attempts = attempts;
        dummyHash = encoder.encode("unused");
    }

    /** Sends a code, or silently does nothing: the caller must not learn whether the account exists. */
    @Transactional
    public void forgot(String email) {
        // 1. Do the same expensive work even for an unknown address.
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        String hash = encoder.encode(code);
        AppUser user = users.findLockedByEmail(AuthService.normalise(email)).orElse(null);
        if (user == null) {
            return;
        }

        // 2. Replace the old code, unless one was just sent or there were too many wrong guesses.
        PasswordReset reset = resets.findById(user.getId()).orElseGet(() -> new PasswordReset(user.getId()));
        Instant now = Instant.now();
        if (!reset.canSendCode(now)) {
            return;
        }
        reset.newCode(hash, now);
        resets.save(reset);

        // 3. The e-mail is queued in this transaction, so a saved code always has its e-mail.
        mail.queuePasswordReset(user.getId(),
                "Use this code to set a new password:\n" + code + "\nIt expires in 10 minutes.\n"
                        + "If you did not ask for it, ignore this e-mail. Your password has not changed.");
    }

    /** @return false if the code is wrong, expired, already used, or there were too many guesses */
    @Transactional
    public boolean reset(String email, String code, String password) {
        // 1. Is there a code that may still be tried?
        AppUser user = users.findLockedByEmail(AuthService.normalise(email)).orElse(null);
        PasswordReset reset = user == null ? null : resets.findById(user.getId()).orElse(null);
        Instant now = Instant.now();
        if (reset == null || !reset.canTryCode(now)) {
            encoder.matches("unused", dummyHash); // takes as long as a real check
            return false;
        }

        // 2. Is it the right one? Return instead of throwing: an exception would roll back the count.
        String guess = code != null && code.matches("[0-9]{6}") ? code : "invalid";
        if (!encoder.matches(guess, reset.getCodeHash())) {
            reset.wrongGuess(now);
            return false;
        }

        // 3. Set the password and log the account out everywhere.
        user.setPasswordHash(auth.hashPassword(password));
        reset.removeCode();
        attempts.clearEmail(user.getEmail());
        endSessions(user, null);
        return true;
    }

    /** Changes the password and ends the user's other sessions, in case someone else is using one. */
    @Transactional
    public void change(CurrentUser principal, String current, String password, String sessionId) {
        AppUser user = users.findLockedByEmail(principal.getUsername()).orElseThrow();
        if (user.getPasswordHash() == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Use Forgot password to set a password first");
        }
        if (current == null || !encoder.matches(current, user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Your current password is wrong");
        }
        user.setPasswordHash(auth.hashPassword(password));
        resets.findById(user.getId()).ifPresent(PasswordReset::removeCode);
        endSessions(user, sessionId);
    }

    private void endSessions(AppUser user, String keep) {
        sessions.findByPrincipalName(user.getEmail()).keySet().stream()
                .filter(id -> !id.equals(keep)).forEach(sessions::deleteById);
    }
}
