package com.fundflow.investor;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvestorRepository extends JpaRepository<Investor, UUID> {
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE investor SET reminded_at = now()
            WHERE id = :id AND kyc_status = 'CHANGES_REQUESTED'
              AND version = :version AND (reminded_at IS NULL OR reminded_at <= now() - interval '24 hours')
            """)
    int remind(UUID id, long version);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Investor> findLockedByUserId(UUID userId);

    Optional<Investor> findByUserId(UUID userId);

    List<Investor> findByKycStatusOrderByCreatedAt(KycStatus status);
}
