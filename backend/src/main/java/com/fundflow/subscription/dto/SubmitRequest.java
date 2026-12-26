package com.fundflow.subscription.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.UUID;

public record SubmitRequest(
        @NotNull UUID fundId,
        @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal amount) {
}
