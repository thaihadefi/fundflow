package com.fundflow.ledger;

import com.fundflow.ledger.dto.LedgerEntryResponse;
import com.fundflow.ledger.dto.ReconciliationResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LedgerRepository extends JpaRepository<LedgerEntry, Long> {

    @Query("""
            SELECT new com.fundflow.ledger.dto.LedgerEntryResponse(
                e.id, e.type, e.amount, e.committedAfter, e.subscriptionId, u.email, e.createdAt)
            FROM LedgerEntry e JOIN AppUser u ON u.id = e.actorId
            WHERE e.fundId = :fundId
            ORDER BY e.id
            """)
    List<LedgerEntryResponse> findByFund(UUID fundId);

    /** One statement, so both numbers come from the same moment even while others are committing. */
    @Query("""
            SELECT new com.fundflow.ledger.dto.ReconciliationResponse(
                f.committedAmount, (SELECT COALESCE(SUM(e.amount), 0) FROM LedgerEntry e WHERE e.fundId = f.id))
            FROM Fund f WHERE f.id = :fundId
            """)
    ReconciliationResponse reconcile(UUID fundId);
}
