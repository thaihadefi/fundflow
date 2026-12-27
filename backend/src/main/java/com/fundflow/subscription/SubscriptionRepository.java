package com.fundflow.subscription;

import com.fundflow.subscription.dto.SubscriptionResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * The clear/flush options on the write queries matter: such a query goes straight to the database,
 * so Hibernate must forget the copies it holds, or later reads would return old values.
 */
public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE subscription SET reminded_at = now()
            WHERE id = :id AND status = 'CHANGES_REQUESTED'
              AND version = :version AND (reminded_at IS NULL OR reminded_at <= now() - interval '24 hours')
            """)
    int remind(UUID id, long version);

    /** One query with joins, instead of loading a fund and an investor for every row. */
    String SELECT_RESPONSE = """
            SELECT new com.fundflow.subscription.dto.SubscriptionResponse(
                s.id, s.fundId, f.name, f.currency, s.investorId, i.legalName,
                s.requestedAmount, s.acceptedAmount, s.status, s.reason, s.createdAt, s.version)
            FROM Subscription s
            JOIN Fund f ON f.id = s.fundId
            JOIN Investor i ON i.id = s.investorId
            """;

    /**
     * The database decides whether the key is new. If the same key is being inserted by another
     * transaction, this waits for that transaction to finish first.
     *
     * @return 1 if inserted, 0 if this investor already used the key
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO subscription
                (id, fund_id, investor_id, requested_amount, status, idempotency_key, created_at, updated_at)
            VALUES (:id, :fundId, :investorId, :amount, 'SUBMITTED', :key, now(), now())
            ON CONFLICT (investor_id, idempotency_key) DO NOTHING
            """)
    int insertIfNew(UUID id, UUID fundId, UUID investorId, BigDecimal amount, String key);

    Subscription findByInvestorIdAndIdempotencyKey(UUID investorId, String idempotencyKey);

    /** Changes the status only if it is still what the caller saw; 0 means someone else was faster. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Subscription s
            SET s.status = :next, s.acceptedAmount = :acceptedAmount, s.reason = :reason, s.updatedAt = CURRENT_TIMESTAMP,
                s.version = s.version + 1, s.remindedAt = null,
                s.originalAmount = coalesce(s.originalAmount, s.requestedAmount), s.requestedAmount = :requested
            WHERE s.id = :id AND s.status = :expected AND s.version = :version
            """)
    int changeStatus(UUID id, SubscriptionStatus expected, SubscriptionStatus next, BigDecimal acceptedAmount,
            String reason, long version, BigDecimal requested);

    @Query(SELECT_RESPONSE + "WHERE s.id = :id")
    SubscriptionResponse findResponse(UUID id);

    @Query(SELECT_RESPONSE + "WHERE i.userId = :userId AND (:fundId IS NULL OR s.fundId = :fundId) ORDER BY s.createdAt DESC")
    List<SubscriptionResponse> findByInvestorUser(UUID userId, UUID fundId);

    @Query(SELECT_RESPONSE + "WHERE f.managerId = :managerId AND (:fundId IS NULL OR s.fundId = :fundId) ORDER BY s.createdAt DESC")
    List<SubscriptionResponse> findByFundManager(UUID managerId, UUID fundId);

    @Query(SELECT_RESPONSE + "WHERE (:fundId IS NULL OR s.fundId = :fundId) ORDER BY s.createdAt DESC")
    List<SubscriptionResponse> findAllResponses(UUID fundId);
}
