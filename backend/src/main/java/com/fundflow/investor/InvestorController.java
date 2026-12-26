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
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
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

    @GetMapping("/documents")
    ApiResponse<List<KycPolicy.Document>> documents(@RequestParam InvestorType type) {
        return ApiResponse.ok(investorService.requirements(type));
    }

    @PutMapping("/me/draft")
    @PreAuthorize("hasRole('INVESTOR')")
    ApiResponse<InvestorResponse> draft(@Valid @RequestBody SubmitProfileRequest request,
            @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(investorService.draft(request, user));
    }

    @PutMapping("/me/documents/{type}")
    @PreAuthorize("hasRole('INVESTOR')")
    ApiResponse<InvestorResponse> upload(@PathVariable String type, @RequestParam MultipartFile file,
            @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(investorService.upload(type, file, user));
    }

    @GetMapping("/{id}/documents/{type}")
    ResponseEntity<byte[]> download(@PathVariable UUID id, @PathVariable String type,
            @AuthenticationPrincipal CurrentUser user) {
        var file = investorService.download(id, type, user);
        var disposition = ContentDisposition.inline().filename(file.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok().header("Content-Disposition", disposition.toString())
                .header("Content-Type", file.contentType()).header("X-Content-Type-Options", "nosniff")
                .body(file.content());
    }

    @PostMapping("/{id}/remind")
    @PreAuthorize("hasRole('COMPLIANCE')")
    ApiResponse<InvestorResponse> remind(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(investorService.remind(id, user));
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
