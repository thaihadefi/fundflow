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

@Entity
public class OutboxMessage {

    public enum Status {
        PENDING,
        SENT,
        FAILED
    }

    private static final int MAX_ATTEMPTS = 8;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID recipientId;
    private String subject;
    private String body;
    @Enumerated(EnumType.STRING)
    private Status status;
    private int attempts;
    private Instant nextAttemptAt;
    private Instant createdAt;
    private Instant sentAt;

    protected OutboxMessage() {
        // for JPA
    }

    OutboxMessage(Notice notice) {
        this.recipientId = notice.recipientId();
        this.subject = notice.title();
        this.body = notice.text();
        this.status = Status.PENDING;
        this.createdAt = Instant.now();
        this.nextAttemptAt = createdAt;
    }

    void markSent() {
        attempts++;
        status = Status.SENT;
        sentAt = Instant.now();
    }

    /** Waits 2, 4, 8... seconds between attempts, then gives up so one bad message is not retried forever. */
    void markAttemptFailed() {
        attempts++;
        if (attempts >= MAX_ATTEMPTS) {
            status = Status.FAILED;
        } else {
            nextAttemptAt = Instant.now().plus(Duration.ofSeconds(1L << attempts));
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

    public Status getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }
}
