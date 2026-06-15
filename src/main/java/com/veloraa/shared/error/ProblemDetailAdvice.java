package com.veloraa.shared.error;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Translates exceptions into RFC 7807 {@code application/problem+json} responses
 * with a stable machine {@code code} field. This is the one place errors become
 * HTTP - controllers and services just throw {@link AppException}.
 */
@RestControllerAdvice
public class ProblemDetailAdvice {

    private static final Logger log = LoggerFactory.getLogger(ProblemDetailAdvice.class);
    private static final String TYPE_BASE = "https://docs.veloraa.dev/errors/";

    /** When true, the real cause of an unexpected 500 is returned in the response (debugging aid).
     *  Set EXPOSE_ERROR_DETAIL=false before opening the app to the public. */
    private final boolean exposeDetail;

    ProblemDetailAdvice(@Value("${veloraa.errors.expose-detail:true}") boolean exposeDetail) {
        this.exposeDetail = exposeDetail;
    }

    @ExceptionHandler(AppException.class)
    public ProblemDetail handleApp(AppException ex) {
        ErrorCode code = ex.code();
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(code.status(), ex.getMessage());
        pd.setTitle(titleOf(code));
        pd.setType(URI.create(TYPE_BASE + slug(code)));
        pd.setProperty("code", code.name());
        ex.properties().forEach(pd::setProperty);
        return pd;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed");
        pd.setTitle(titleOf(ErrorCode.VALIDATION_ERROR));
        pd.setType(URI.create(TYPE_BASE + slug(ErrorCode.VALIDATION_ERROR)));
        pd.setProperty("code", ErrorCode.VALIDATION_ERROR.name());

        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> fieldErrors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));
        pd.setProperty("errors", fieldErrors);
        return pd;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception at {} {}", request.getMethod(), request.getRequestURI(), ex);
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String cause = root.getClass().getSimpleName() + (root.getMessage() != null ? ": " + root.getMessage() : "");
        String detail = exposeDetail ? cause : "An unexpected error occurred";
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, detail);
        pd.setTitle(titleOf(ErrorCode.INTERNAL));
        pd.setType(URI.create(TYPE_BASE + slug(ErrorCode.INTERNAL)));
        pd.setProperty("code", ErrorCode.INTERNAL.name());
        if (exposeDetail) {
            pd.setProperty("cause", cause);
        }
        return pd;
    }

    private static String titleOf(ErrorCode code) {
        return switch (code) {
            case VALIDATION_ERROR -> "Validation error";
            case UNAUTHENTICATED -> "Authentication required";
            case FORBIDDEN -> "Forbidden";
            case NOT_FOUND -> "Not found";
            case CONFLICT -> "Conflict";
            case INSUFFICIENT_CREDITS -> "Insufficient credits";
            case RATE_LIMITED -> "Too many requests";
            case UPSTREAM_ERROR -> "Upstream service error";
            case INTERNAL -> "Internal server error";
        };
    }

    private static String slug(ErrorCode code) {
        return code.name().toLowerCase().replace('_', '-');
    }
}
