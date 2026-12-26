package com.fundflow.common;

/** The body of every response. {@code code} is "OK" or the name of an {@link ErrorCode}. */
public record ApiResponse<T>(String code, String msg, T data) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>("OK", "Success", data);
    }

    public static ApiResponse<Void> error(ErrorCode code, String msg) {
        return new ApiResponse<>(code.name(), msg, null);
    }
}
