package com.fundflow.investor;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewCommentRepository extends JpaRepository<ReviewComment, UUID> {

    List<ReviewComment> findByInvestorIdAndResolvedAtIsNullOrderByCreatedAt(UUID investorId);
}
