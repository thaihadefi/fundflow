package com.fundflow.fund;

import com.fundflow.common.ApiResponse;
import com.fundflow.fund.dto.CreateFundRequest;
import com.fundflow.fund.dto.FundResponse;
import com.fundflow.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/funds")
public class FundController {

    private final FundService fundService;

    public FundController(FundService fundService) {
        this.fundService = fundService;
    }

    @GetMapping
    ApiResponse<List<FundResponse>> list(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(fundService.list(user));
    }

    @GetMapping("/{id}")
    ApiResponse<FundResponse> get(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(fundService.get(id, user));
    }

    @PostMapping
    @PreAuthorize("hasRole('FUND_MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<FundResponse> create(
            @Valid @RequestBody CreateFundRequest request, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(fundService.create(request, user));
    }

    @PostMapping("/{id}/open")
    @PreAuthorize("hasRole('FUND_MANAGER')")
    ApiResponse<FundResponse> open(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(fundService.open(id, user));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasRole('FUND_MANAGER')")
    ApiResponse<FundResponse> close(@PathVariable UUID id, @AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(fundService.close(id, user));
    }
}
