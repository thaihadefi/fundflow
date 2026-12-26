package com.fundflow.fund;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A private fund. The hard cap is the most money it may accept. */
@Entity
public class Fund {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID managerId;
    private String name;
    private BigDecimal hardCap;
    private BigDecimal minTicket;
    /**
     * Read-only here. Only the conditional updates in {@link FundRepository} may change it;
     * saving a stale copy of this entity must never overwrite it.
     */
    @Column(insertable = false, updatable = false)
    private BigDecimal committedAmount = BigDecimal.ZERO;
    @Enumerated(EnumType.STRING)
    private FundStatus status;
    private Instant createdAt;

    protected Fund() {
        // for JPA
    }

    public Fund(UUID managerId, String name, BigDecimal hardCap, BigDecimal minTicket) {
        this.managerId = managerId;
        this.name = name;
        this.hardCap = hardCap;
        this.minTicket = minTicket;
        this.status = FundStatus.DRAFT;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getManagerId() {
        return managerId;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getHardCap() {
        return hardCap;
    }

    public BigDecimal getMinTicket() {
        return minTicket;
    }

    public BigDecimal getCommittedAmount() {
        return committedAmount;
    }

    public FundStatus getStatus() {
        return status;
    }
}
