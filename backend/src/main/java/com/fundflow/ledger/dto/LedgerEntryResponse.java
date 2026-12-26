package com.fundflow.ledger.dto;

import com.fundflow.ledger.LedgerEntry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LedgerEntryResponse(Long id, LedgerEntry.Type type, BigDecimal amount, BigDecimal committedAfter,
        UUID subscriptionId, String actorEmail, Instant createdAt) {
}
