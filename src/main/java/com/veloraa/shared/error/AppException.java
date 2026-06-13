package com.veloraa.shared.error;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The single exception type the application throws for expected, client-facing
 * failures. It carries an {@link ErrorCode} (which fixes the HTTP status) plus an
 * optional bag of extra properties that are serialized into the RFC 7807 response
 * body (e.g. {@code balance} and {@code required} on an insufficient-credits error).
 *
 * <p>Unexpected/bug failures should NOT use this type - let them bubble up so the
 * {@link ProblemDetailAdvice} maps them to a generic 500 without leaking detail.
 */
public class AppException extends RuntimeException {

    private final ErrorCode code;
    private final transient Map<String, Object> properties = new LinkedHashMap<>();

    public AppException(ErrorCode code, String detail) {
        super(detail);
        this.code = code;
    }

    public AppException withProperty(String key, Object value) {
        properties.put(key, value);
        return this;
    }

    public ErrorCode code() {
        return code;
    }

    public Map<String, Object> properties() {
        return properties;
    }

    // ---- convenience factories ------------------------------------------------

    public static AppException notFound(String detail) {
        return new AppException(ErrorCode.NOT_FOUND, detail);
    }

    public static AppException conflict(String detail) {
        return new AppException(ErrorCode.CONFLICT, detail);
    }

    public static AppException forbidden(String detail) {
        return new AppException(ErrorCode.FORBIDDEN, detail);
    }

    public static AppException unauthenticated(String detail) {
        return new AppException(ErrorCode.UNAUTHENTICATED, detail);
    }

    public static AppException upstream(String detail) {
        return new AppException(ErrorCode.UPSTREAM_ERROR, detail);
    }

    public static AppException validation(String detail) {
        return new AppException(ErrorCode.VALIDATION_ERROR, detail);
    }

    public static AppException insufficientCredits(int required, int balance) {
        return new AppException(ErrorCode.INSUFFICIENT_CREDITS,
                "This action costs %d credit(s); balance is %d.".formatted(required, balance))
                .withProperty("required", required)
                .withProperty("balance", balance);
    }
}
