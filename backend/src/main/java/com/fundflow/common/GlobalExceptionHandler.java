package com.fundflow.common;

import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every exception into the same JSON shape, so controllers contain no error handling. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiResponse<Void>> onBusinessRule(BusinessException e) {
        return respond(e.code(), e.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiResponse<Void>> onAccessDenied(AccessDeniedException e) {
        return respond(ErrorCode.FORBIDDEN, "Your role cannot do this");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ApiResponse<Void>> onStaleVersion(OptimisticLockingFailureException e) {
        return respond(ErrorCode.CONCURRENT_CHANGE, "Someone else changed this record; reload and try again");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> onUnexpected(Exception e) {
        log.error("Unexpected error", e);
        return respond(ErrorCode.INTERNAL_ERROR, "Something went wrong");
    }

    /** Errors raised by Spring MVC itself: bad JSON, failed validation, missing header, unknown path. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (e instanceof org.springframework.web.multipart.MaxUploadSizeExceededException) {
            return ResponseEntity.badRequest().body(ApiResponse.error(ErrorCode.INVALID_REQUEST, "The file must be at most 5 MB"));
        }
        ErrorCode code;
        String message;
        if (status.is5xxServerError()) {
            log.error("Unexpected error", e);
            code = ErrorCode.INTERNAL_ERROR;
            message = "Something went wrong";
        } else if (e instanceof MethodArgumentNotValidException invalid) {
            code = ErrorCode.INVALID_REQUEST;
            message = invalid.getBindingResult().getFieldErrors().stream()
                    .map(field -> field.getField() + " " + field.getDefaultMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
        } else {
            code = status.value() == HttpStatus.NOT_FOUND.value() ? ErrorCode.NOT_FOUND : ErrorCode.INVALID_REQUEST;
            message = "The request is not valid";
        }
        return ResponseEntity.status(status).headers(headers).body(ApiResponse.error(code, message));
    }

    private static ResponseEntity<ApiResponse<Void>> respond(ErrorCode code, String message) {
        return ResponseEntity.status(code.status()).body(ApiResponse.error(code, message));
    }
}
