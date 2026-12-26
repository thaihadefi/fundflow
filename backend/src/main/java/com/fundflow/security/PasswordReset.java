package com.fundflow.security;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One account's reset code and its recent wrong guesses. The limits live here; the caller must hold
 * the lock on the account, so they also hold when requests arrive at the same moment.
 */
@Entity
class PasswordReset {

    private static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    private static final Duration PAUSE_BETWEEN_CODES = Duration.ofSeconds(60);
    private static final int MAX_WRONG_GUESSES = 5;
    private static final Duration GUESS_WINDOW = Duration.ofHours(1);

    @Id
    private UUID userId;
    /** Null when there is no code to use. */
    private String codeHash;
    private Instant sentAt;
    /** When each recent wrong guess happened, in epoch milliseconds. A new code does not clear it. */
    private List<Long> failures = new ArrayList<>();

    protected PasswordReset() {
        // for JPA
    }

    PasswordReset(UUID userId) {
        this.userId = userId;
    }

    boolean canSendCode(Instant now) {
        boolean pauseIsOver = sentAt == null || !sentAt.plus(PAUSE_BETWEEN_CODES).isAfter(now);
        return pauseIsOver && hasGuessesLeft(now);
    }

    void newCode(String hash, Instant now) {
        codeHash = hash;
        sentAt = now;
    }

    boolean canTryCode(Instant now) {
        return codeHash != null && sentAt.plus(CODE_LIFETIME).isAfter(now) && hasGuessesLeft(now);
    }

    void wrongGuess(Instant now) {
        failures.add(now.toEpochMilli());
    }

    /** A code works once. The guesses stay, so using a code does not give new ones. */
    void removeCode() {
        codeHash = null;
    }

    String getCodeHash() {
        return codeHash;
    }

    private boolean hasGuessesLeft(Instant now) {
        failures.removeIf(time -> time <= now.minus(GUESS_WINDOW).toEpochMilli());
        return failures.size() < MAX_WRONG_GUESSES;
    }
}
