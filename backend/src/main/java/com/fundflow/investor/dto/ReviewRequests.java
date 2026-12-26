package com.fundflow.investor.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;

/** What Compliance can send. {@code version} is the profile version the reviewer was looking at. */
public final class ReviewRequests {

    private ReviewRequests() {
    }

    public record Approve(@NotNull Long version, @NotNull Set<String> confirmedChecklist) {
    }

    public record RequestChanges(@NotNull Long version, @NotEmpty @Size(max = 20) List<@NotNull @Valid Comment> comments) {
    }

    public record Comment(@NotBlank String field, @NotBlank @Size(max = 500) String message) {
    }

    public record Reject(@NotNull Long version, @NotBlank @Size(max = 500) String reason) {
    }
}
