package com.fundflow.fund.dto;

import com.fundflow.common.Currency;
import com.fundflow.fund.Fund;
import com.fundflow.fund.FundStatus;
import java.math.BigDecimal;
import java.util.UUID;

public record FundResponse(
        UUID id,
        String name,
        Currency currency,
        BigDecimal hardCap,
        BigDecimal minTicket,
        BigDecimal committedAmount,
        BigDecimal remaining,
        FundStatus status,
        boolean mine) {

    public static FundResponse from(Fund fund, UUID userId) {
        return new FundResponse(
                fund.getId(),
                fund.getName(),
                fund.getCurrency(),
                fund.getHardCap(),
                fund.getMinTicket(),
                fund.getCommittedAmount(),
                fund.getHardCap().subtract(fund.getCommittedAmount()),
                fund.getStatus(),
                fund.getManagerId().equals(userId));
    }
}
