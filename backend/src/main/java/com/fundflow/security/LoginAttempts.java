package com.fundflow.security;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.scheduling.annotation.Scheduled;

@Repository
class LoginAttempts {

    private final JdbcClient db;

    LoginAttempts(JdbcClient db) {
        this.db = db;
    }

    // One statement commits before the password check and locks only this pair.
    public boolean reserve(String address, String email) {
        return db.sql("""
                INSERT INTO login_attempts (address, email, attempts, expires_at)
                VALUES (?, left(?, 254), 1, now() + interval '15 minutes')
                ON CONFLICT (address, email) DO UPDATE
                    SET attempts = CASE WHEN login_attempts.expires_at <= now() THEN 1
                                        ELSE login_attempts.attempts + 1 END,
                        expires_at = CASE WHEN login_attempts.expires_at <= now() THEN excluded.expires_at
                                          ELSE login_attempts.expires_at END
                    WHERE login_attempts.expires_at <= now() OR login_attempts.attempts < 10
                RETURNING attempts
                """).params(address, email).query(Integer.class).optional().isPresent();
    }

    @Scheduled(fixedDelayString = "PT1H")
    public void deleteExpired() {
        db.sql("DELETE FROM login_attempts WHERE expires_at <= now()").update();
    }

    public void clearEmail(String email) {
        db.sql("DELETE FROM login_attempts WHERE email = ?").param(email).update();
    }

    public void clear(String address, String email) {
        db.sql("DELETE FROM login_attempts WHERE address = ? AND email = ?")
                .params(address, email).update();
    }
}
