package com.fundflow.investor;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** An investor's KYC profile. Once approved it is reused for every fund. */
@Entity
public class Investor {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID userId;
    private String legalName;
    private String country;
    @Enumerated(EnumType.STRING)
    private InvestorType investorType;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> details;
    @Enumerated(EnumType.STRING)
    private KycStatus kycStatus;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> confirmedChecklist = List.of();
    private String rejectReason;
    /** Optimistic lock: a reviewer can only decide on the exact version they read. */
    @Version
    private long version;
    private Instant createdAt;
    private Instant remindedAt;

    protected Investor() {
        // for JPA
    }

    public Investor(UUID userId) {
        this.userId = userId;
        this.kycStatus = KycStatus.DRAFT;
        this.createdAt = Instant.now();
    }

    /** A draft save keeps open comments and the current review state. */
    public void saveAnswers(boolean draft, String legalName, String country, InvestorType type, Map<String, String> details) {
        this.legalName = legalName;
        this.country = country;
        this.investorType = type;
        this.details = details;
        if (!draft) {
            this.kycStatus = KycStatus.PENDING;
            this.remindedAt = null;
        }
    }

    public void approve(List<String> confirmedChecklist) {
        this.confirmedChecklist = confirmedChecklist;
        this.kycStatus = KycStatus.APPROVED;
    }

    public void requestChanges() {
        this.kycStatus = KycStatus.CHANGES_REQUESTED;
    }

    public void reject(String reason) {
        this.rejectReason = reason;
        this.kycStatus = KycStatus.REJECTED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getCountry() {
        return country;
    }

    public InvestorType getInvestorType() {
        return investorType;
    }

    public Map<String, String> getDetails() {
        return details;
    }

    public KycStatus getKycStatus() {
        return kycStatus;
    }

    public List<String> getConfirmedChecklist() {
        return confirmedChecklist;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public long getVersion() {
        return version;
    }
}
