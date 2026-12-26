package com.fundflow.fund;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FundRepository extends JpaRepository<Fund, UUID> {

    @Query("SELECT f FROM Fund f WHERE f.status <> FundStatus.DRAFT OR f.managerId = :userId ORDER BY f.createdAt DESC")
    List<Fund> findVisibleTo(UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Fund f SET f.status = :next WHERE f.id = :id AND f.status = :expected")
    int changeStatus(UUID id, FundStatus expected, FundStatus next);

    /**
     * The hard-cap guard. Checking and writing are one statement, so there is no gap between them.
     *
     * <p>When two transactions hit the same fund, the second waits for the first one's row lock,
     * then PostgreSQL evaluates the WHERE again on the committed value. This holds however many
     * instances of the application are running.
     *
     * @return 1 if the amount was committed, 0 if the fund is not open or has no room
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE fund SET committed_amount = committed_amount + :amount
            WHERE id = :id AND status = 'OPEN' AND committed_amount + :amount <= hard_cap
            """)
    int commit(UUID id, BigDecimal amount);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE fund SET committed_amount = committed_amount - :amount
            WHERE id = :id AND status = 'OPEN'
            """)
    int release(UUID id, BigDecimal amount);

    @Query("SELECT f.committedAmount FROM Fund f WHERE f.id = :id")
    BigDecimal findCommittedAmount(UUID id);
}
