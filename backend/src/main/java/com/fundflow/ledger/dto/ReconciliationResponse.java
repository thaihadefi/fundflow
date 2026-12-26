package com.fundflow.ledger.dto;

import java.math.BigDecimal;

public record ReconciliationResponse(BigDecimal committedAmount, BigDecimal ledgerTotal, boolean matches) {

    public ReconciliationResponse(BigDecimal committedAmount, BigDecimal ledgerTotal) {
        this(committedAmount, ledgerTotal, committedAmount.compareTo(ledgerTotal) == 0);
    }
}
