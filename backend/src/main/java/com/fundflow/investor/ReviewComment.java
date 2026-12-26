package com.fundflow.investor;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;

/** A reviewer's note on one field. It stays open until the investor resubmits. */
@Entity
public class ReviewComment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID investorId;
    private String fieldKey;
    private String message;
    private UUID authorId;
    private Instant createdAt;
    private Instant resolvedAt;

    protected ReviewComment() {
        // for JPA
    }

    public ReviewComment(UUID investorId, String fieldKey, String message, UUID authorId) {
        this.investorId = investorId;
        this.fieldKey = fieldKey;
        this.message = message;
        this.authorId = authorId;
        this.createdAt = Instant.now();
    }

    public String getFieldKey() {
        return fieldKey;
    }

    public String getMessage() {
        return message;
    }

    public void resolve() {
        this.resolvedAt = Instant.now();
    }
}
