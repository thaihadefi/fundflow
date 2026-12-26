package com.fundflow.investor;

import com.fundflow.activity.ActivityResponse;
import com.fundflow.common.ApiResponse;
import com.fundflow.investor.dto.InvestorResponse;
import com.fundflow.investor.dto.InvestorSummary;
import com.fundflow.investor.dto.ReviewRequests;
import com.fundflow.investor.dto.SubmitProfileRequest;
import com.fundflow.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/investors")
public class InvestorController {

    private final InvestorService investorService;

    public InvestorController(InvestorService investorService) {
        this.investorService = investorService;
    }

    @GetMapping("/form")
    ApiResponse<List<FormField>> form(@RequestParam InvestorType type) {
        return ApiResponse.ok(investorService.form(type));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('INVESTOR')")
    ApiResponse<InvestorResponse> getMine(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(investorService.getMine(user));
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('INVESTOR')")
    ApiResponse<InvestorResponse> submitMine(
            @Valid @RequestBody SubmitProfileRequest request, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(investorService.submitMine(request, user));
    }

    @GetMapping
    @PreAuthorize("hasRole('COMPLIANCE')")
    ApiResponse<List<InvestorSummary>> list(@RequestParam(defaultValue = "PENDING") KycStatus status) {
        return ApiResponse.ok(investorService.list(status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('COMPLIANCE')")
    ApiResponse<InvestorResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(investorService.getForReview(id));
    }

    @GetMapping("/{id}/activity")
    ApiResponse<List<ActivityResponse>> activity(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(investorService.timeline(id, user));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('COMPLIANCE')")
    ApiResponse<InvestorResponse> approve(@PathVariable UUID id,
            @Valid @RequestBody ReviewRequests.Approve request, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(investorService.approve(id, request, user));
    }

    @PostMapping("/{id}/request-changes")
    @PreAuthorize("hasRole('COMPLIANCE')")
    ApiResponse<InvestorResponse> requestChanges(@PathVariable UUID id,
            @Valid @RequestBody ReviewRequests.RequestChanges request, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(investorService.requestChanges(id, request, user));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('COMPLIANCE')")
    ApiResponse<InvestorResponse> reject(@PathVariable UUID id,
            @Valid @RequestBody ReviewRequests.Reject request, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(investorService.reject(id, request, user));
    }
}
