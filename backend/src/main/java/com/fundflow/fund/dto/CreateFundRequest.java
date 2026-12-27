package com.fundflow.fund.dto;

import com.fundflow.common.Currency;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateFundRequest(
        @NotBlank @Size(max = 200) String name,
        @NotNull Currency currency,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal hardCap,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal minTicket) {
}
