package com.fundflow.investor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvestorRepository extends JpaRepository<Investor, UUID> {

    Optional<Investor> findByUserId(UUID userId);

    List<Investor> findByKycStatusOrderByCreatedAt(KycStatus status);
}
