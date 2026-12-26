package com.fundflow.investor.dto;

import com.fundflow.investor.InvestorType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;

/** {@code details} holds the answers that depend on the investor type. */
public record SubmitProfileRequest(
        @NotBlank @Size(max = 200) String legalName,
        @NotBlank String country,
        @NotNull InvestorType investorType,
        @NotNull Map<String, String> details) {
}
