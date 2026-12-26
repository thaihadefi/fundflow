package com.fundflow.subscription;

import com.fundflow.activity.ActivityResponse;
import com.fundflow.common.ApiResponse;
import com.fundflow.security.CurrentUser;
import com.fundflow.subscription.dto.AcceptRequest;
import com.fundflow.subscription.dto.ReasonRequest;
import com.fundflow.subscription.dto.SubmitRequest;
import com.fundflow.subscription.dto.SubmitResult;
import com.fundflow.subscription.dto.SubscriptionResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.RequestParam;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/subscriptions")
public class SubscriptionController {

    record Decision(@NotNull Long version) {}
    record Review(@NotNull Long version, @NotBlank @Size(max = 500) String reason) {}

    private final BatchAcceptance batch;
    private final SubscriptionService subscriptionService;

    public SubscriptionController(SubscriptionService subscriptionService, BatchAcceptance batch) {
        this.batch = batch;
        this.subscriptionService = subscriptionService;
    }

    /** 201 for a new subscription, 200 when a retry finds the original. */
    @PostMapping
    @PreAuthorize("hasRole('INVESTOR')")
    ResponseEntity<ApiResponse<SubmitResult>> submit(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody SubmitRequest request,
            @AuthenticationPrincipal CurrentUser user) {
        SubmitResult result = subscriptionService.submit(request, idempotencyKey, user);
        HttpStatus status = result.alreadyExists() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(ApiResponse.ok(result));
    }

    @GetMapping
    ApiResponse<List<SubscriptionResponse>> list(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(required = false) UUID fundId) {
        return ApiResponse.ok(subscriptionService.list(user, fundId));
    }

    @GetMapping("/{id}")
    ApiResponse<SubscriptionResponse> get(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.get(id, user));
    }

    @GetMapping("/{id}/activity")
    ApiResponse<List<ActivityResponse>> activity(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.timeline(id, user));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('COMPLIANCE')")
    ApiResponse<SubscriptionResponse> approve(@PathVariable UUID id, @Valid @RequestBody Decision request,
            @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.approve(id, request.version(), user));
    }

    @PostMapping("/{id}/accept")
    @PreAuthorize("hasRole('FUND_MANAGER')")
    ApiResponse<SubscriptionResponse> accept(@PathVariable UUID id,
            @Valid @RequestBody AcceptRequest request, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.accept(id, request.amount(), request.version(), user));
    }

    @PostMapping("/{id}/void")
    @PreAuthorize("hasRole('FUND_MANAGER')")
    ApiResponse<SubscriptionResponse> voidAcceptance(@PathVariable UUID id,
            @Valid @RequestBody ReasonRequest request, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.voidAcceptance(id, request.reason().strip(), user));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('COMPLIANCE', 'FUND_MANAGER')")
    ApiResponse<SubscriptionResponse> reject(@PathVariable UUID id,
            @Valid @RequestBody Review request, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.reject(id, request.reason().strip(), request.version(), user));
    }

    @PostMapping("/{id}/request-changes")
    @PreAuthorize("hasAnyRole('COMPLIANCE', 'FUND_MANAGER')")
    ApiResponse<SubscriptionResponse> changes(@PathVariable UUID id, @Valid @RequestBody Review request,
            @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.requestChanges(id, request.reason().strip(), request.version(), user));
    }

    @PostMapping("/{id}/resubmit")
    @PreAuthorize("hasRole('INVESTOR')")
    ApiResponse<SubscriptionResponse> resubmit(@PathVariable UUID id, @Valid @RequestBody AcceptRequest request,
            @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.resubmit(id, request.amount(), request.version(), user));
    }

    @PostMapping("/{id}/remind")
    @PreAuthorize("hasAnyRole('COMPLIANCE', 'FUND_MANAGER')")
    ApiResponse<SubscriptionResponse> remind(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.remind(id, user));
    }

    @PostMapping("/batch-accept")
    @PreAuthorize("hasRole('FUND_MANAGER')")
    ApiResponse<List<BatchAcceptance.Result>> batch(@Valid @RequestBody BatchAcceptance.Request request,
            @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(batch.accept(request.items(), user));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('INVESTOR')")
    ApiResponse<SubscriptionResponse> cancel(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(subscriptionService.cancel(id, user));
    }
}
