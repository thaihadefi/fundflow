package com.fundflow.subscription.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** The manager may accept less than the investor asked for. */
public record AcceptRequest(@NotNull Long version, @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal amount) {
}
