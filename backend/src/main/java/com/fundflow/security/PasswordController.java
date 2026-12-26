package com.fundflow.security;

import com.fundflow.common.ApiResponse;
import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Password recovery is public. Changing a password requires a session. */
@RestController
@RequestMapping("/api/v1/auth/password")
class PasswordController {
    record Forgot(String email) {}
    record Reset(String email, String code, String newPassword) {}
    record Change(String currentPassword, String newPassword) {}

    private final PasswordService passwords;

    PasswordController(PasswordService passwords) {
        this.passwords = passwords;
    }

    @PostMapping("/forgot")
    ApiResponse<Void> forgot(@RequestBody Forgot request) {
        passwords.forgot(request.email());
        return ApiResponse.ok(null);
    }

    @PostMapping("/reset")
    ApiResponse<Void> reset(@RequestBody Reset request) {
        if (!passwords.reset(request.email(), request.code(), request.newPassword())) {
            throw new BusinessException(ErrorCode.INVALID_CODE, "The code is wrong or has expired");
        }
        return ApiResponse.ok(null);
    }

    @PostMapping("/change")
    ApiResponse<Void> change(@AuthenticationPrincipal CurrentUser user, HttpSession session,
            @RequestBody Change request) {
        passwords.change(user, request.currentPassword(), request.newPassword(), session.getId());
        return ApiResponse.ok(null);
    }
}
