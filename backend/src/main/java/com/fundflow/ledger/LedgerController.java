package com.fundflow.ledger;

import com.fundflow.common.ApiResponse;
import com.fundflow.ledger.dto.LedgerEntryResponse;
import com.fundflow.ledger.dto.ReconciliationResponse;
import com.fundflow.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/funds/{fundId}")
@PreAuthorize("hasAnyRole('FUND_MANAGER', 'COMPLIANCE')")
public class LedgerController {

    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @GetMapping("/ledger")
    ApiResponse<List<LedgerEntryResponse>> list(@PathVariable UUID fundId, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(ledgerService.list(fundId, user));
    }

    @GetMapping("/reconciliation")
    ApiResponse<ReconciliationResponse> reconcile(@PathVariable UUID fundId, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(ledgerService.reconcile(fundId, user));
    }
}
