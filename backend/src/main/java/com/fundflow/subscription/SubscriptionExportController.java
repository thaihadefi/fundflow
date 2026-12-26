package com.fundflow.subscription;

import com.fundflow.security.CurrentUser;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** CSV download for the manager of a fund. */
@RestController
class SubscriptionExportController {
    private final SubscriptionExport export;

    SubscriptionExportController(SubscriptionExport export) {
        this.export = export;
    }

    @GetMapping("/api/v1/funds/{id}/subscriptions.csv")
    @PreAuthorize("hasRole('FUND_MANAGER')")
    ResponseEntity<byte[]> csv(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser manager) {
        return ResponseEntity.ok().header("Content-Type", "text/csv; charset=UTF-8")
                .header("Content-Disposition", "attachment; filename=\"subscriptions.csv\"")
                .body(export.csv(id, manager).getBytes(StandardCharsets.UTF_8));
    }
}
