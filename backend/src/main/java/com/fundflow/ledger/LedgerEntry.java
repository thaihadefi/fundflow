package com.fundflow.ledger;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One change to a fund's committed amount. A database trigger refuses updates and deletes. */
@Entity
public class LedgerEntry {

    public enum Type {
        COMMITMENT,
        REVERSAL
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID fundId;
    private UUID subscriptionId;
    @Enumerated(EnumType.STRING)
    private Type type;
    /** Positive for a commitment, negative for a reversal. */
    private BigDecimal amount;
    private BigDecimal committedAfter;
    private UUID actorId;
    private Instant createdAt;

    protected LedgerEntry() {
        // for JPA
    }

    LedgerEntry(UUID fundId, UUID subscriptionId, Type type, BigDecimal amount, BigDecimal committedAfter, UUID actorId) {
        this.fundId = fundId;
        this.subscriptionId = subscriptionId;
        this.type = type;
        this.amount = amount;
        this.committedAfter = committedAfter;
        this.actorId = actorId;
        this.createdAt = Instant.now();
    }
}
