package com.fundflow.notification;

import com.fundflow.common.WorkflowEvent.Notice;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** An e-mail waiting to be sent, or already sent. */
@Entity
public class OutboxMessage {

    public enum Status {
        PENDING,
        SENT,
        FAILED
    }

    static final String PASSWORD_RESET = "FundFlow password reset";
    private static final int MAX_ATTEMPTS = 8;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID recipientId;
    private String subject;
    private String body;
    private String path;
    @Enumerated(EnumType.STRING)
    private Status status;
    private int attempts;
    private Instant nextAttemptAt;
    private Instant createdAt;
    private Instant sentAt;

    protected OutboxMessage() {
        // for JPA
    }

    /** @param path the page to open from the e-mail, or null */
    OutboxMessage(Notice notice, String path) {
        this.recipientId = notice.recipientId();
        this.subject = notice.title();
        this.body = notice.text();
        this.path = path;
        this.status = Status.PENDING;
        this.createdAt = Instant.now();
        this.nextAttemptAt = createdAt;
    }

    void markSent() {
        attempts++;
        status = Status.SENT;
        sentAt = Instant.now();
        clearResetCode();
    }

    /** Waits 2, 4, 8... seconds between attempts, then gives up so one bad message is not retried forever. */
    void markAttemptFailed() {
        attempts++;
        if (attempts >= MAX_ATTEMPTS) {
            status = Status.FAILED;
            clearResetCode();
        } else {
            nextAttemptAt = Instant.now().plus(Duration.ofSeconds(1L << attempts));
        }
    }

    // Only pending mail needs the clear text for delivery.
    private void clearResetCode() {
        if (PASSWORD_RESET.equals(subject)) {
            body = "[removed]";
        }
    }

    public Long getId() {
        return id;
    }

    public UUID getRecipientId() {
        return recipientId;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public String getPath() {
        return path;
    }

    public Status getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }
}
