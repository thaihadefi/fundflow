package com.fundflow.subscription.dto;

import com.fundflow.common.Currency;
import com.fundflow.subscription.SubscriptionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SubscriptionResponse(
        UUID id,
        UUID fundId,
        String fundName,
        Currency currency,
        UUID investorId,
        String investorName,
        BigDecimal requestedAmount,
        BigDecimal acceptedAmount,
        SubscriptionStatus status,
        String reason,
        Instant createdAt,
        long version) {
}
