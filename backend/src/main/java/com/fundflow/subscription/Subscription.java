package com.fundflow.subscription;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * An investor's offer to put money into a fund. Read-only as an entity: rows are written by the
 * statements in {@link SubscriptionRepository}, which check and change in one step.
 */
@Entity
public class Subscription {

    @Id
    private UUID id;
    private UUID fundId;
    private UUID investorId;
    private long version;
    private Instant remindedAt;
    private BigDecimal originalAmount;
    private BigDecimal requestedAmount;
    private BigDecimal acceptedAmount;
    @Enumerated(EnumType.STRING)
    private SubscriptionStatus status;
    private String reason;
    private String idempotencyKey;
    private Instant createdAt;
    private Instant updatedAt;

    protected Subscription() {
        // for JPA
    }

    public long getVersion() {
        return version;
    }

    public BigDecimal getOriginalAmount() {
        return originalAmount == null ? requestedAmount : originalAmount;
    }

    public UUID getId() {
        return id;
    }

    public UUID getFundId() {
        return fundId;
    }

    public UUID getInvestorId() {
        return investorId;
    }

    public BigDecimal getRequestedAmount() {
        return requestedAmount;
    }

    public BigDecimal getAcceptedAmount() {
        return acceptedAmount;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }
}
