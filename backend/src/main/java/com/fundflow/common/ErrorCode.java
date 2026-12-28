package com.fundflow.common;

import org.springframework.http.HttpStatus;

/** Every error a client can receive, with its HTTP status. 409 means the request conflicts with the current state. */
public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST),
    INVALID_CODE(HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
    TOO_MANY_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    EMAIL_TAKEN(HttpStatus.CONFLICT),
    INVALID_STATUS(HttpStatus.CONFLICT),
    CONCURRENT_CHANGE(HttpStatus.CONFLICT),
    KYC_NOT_APPROVED(HttpStatus.CONFLICT),
    FUND_NOT_OPEN(HttpStatus.CONFLICT),
    CAPACITY_EXCEEDED(HttpStatus.CONFLICT),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.CONFLICT),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
