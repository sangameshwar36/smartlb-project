package com.smartlb.smartlb_ai.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Centralised exception handler for all REST controllers.
 *
 * <p>Returns consistent JSON error responses. Stack traces and internal
 * implementation details are never exposed to clients.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // -------- Validation errors --------

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
        MethodArgumentNotValidException ex,
        HttpServletRequest request
    ) {
        Map<String, String> fieldErrors = new HashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(fe.getField(), fe.getDefaultMessage());
        }
        ErrorResponse body = new ErrorResponse(
            Instant.now(),
            HttpStatus.BAD_REQUEST.value(),
            "VALIDATION_FAILED",
            "Request validation failed. See 'fieldErrors' for details.",
            request.getRequestURI(),
            fieldErrors
        );
        return ResponseEntity.badRequest().body(body);
    }

    // -------- Business logic errors --------

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflict(
        ConflictException ex, HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(simpleError(HttpStatus.CONFLICT, "CONFLICT", ex.getMessage(), request));
    }

    @ExceptionHandler(QuotaExceededException.class)
    public ResponseEntity<ErrorResponse> handleQuotaExceeded(
        QuotaExceededException ex, HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
            .body(simpleError(HttpStatus.PAYMENT_REQUIRED, "QUOTA_EXCEEDED", ex.getMessage(), request));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(
        ResourceNotFoundException ex, HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(simpleError(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage(), request));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(
        AccessDeniedException ex, HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .body(simpleError(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.getMessage(), request));
    }

    @ExceptionHandler(NoEligibleBackendException.class)
    public ResponseEntity<ErrorResponse> handleNoEligibleBackend(
        NoEligibleBackendException ex, HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(simpleError(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", ex.getMessage(), request));
    }

    @ExceptionHandler(BadGatewayException.class)
    public ResponseEntity<ErrorResponse> handleBadGateway(
        BadGatewayException ex, HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
            .body(simpleError(HttpStatus.BAD_GATEWAY, "BAD_GATEWAY", ex.getMessage(), request));
    }

    @ExceptionHandler(GatewayTimeoutException.class)
    public ResponseEntity<ErrorResponse> handleGatewayTimeout(
        GatewayTimeoutException ex, HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
            .body(simpleError(HttpStatus.GATEWAY_TIMEOUT, "GATEWAY_TIMEOUT", ex.getMessage(), request));
    }

    // -------- Spring Security auth errors --------

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(
        BadCredentialsException ex, HttpServletRequest request
    ) {
        // Generic message to prevent user enumeration
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(simpleError(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                "Invalid email or password.", request));
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<ErrorResponse> handleDisabled(
        DisabledException ex, HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(simpleError(HttpStatus.UNAUTHORIZED, "ACCOUNT_DISABLED",
                "This account has been disabled.", request));
    }

    // -------- Spring Security framework 403 --------

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleSpringAccessDenied(
        org.springframework.security.access.AccessDeniedException ex,
        HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .body(simpleError(HttpStatus.FORBIDDEN, "FORBIDDEN",
                "You do not have permission to perform this action.", request));
    }

    // -------- Catch-all --------

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(
        Exception ex, HttpServletRequest request
    ) {
        // Log full details server-side; return generic message to client
        log.error("Unhandled exception on request {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(simpleError(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "An unexpected error occurred. Please try again later.", request));
    }

    // -------- Helper --------

    private ErrorResponse simpleError(
        HttpStatus status, String code, String message, HttpServletRequest request
    ) {
        return new ErrorResponse(
            Instant.now(), status.value(), code, message, request.getRequestURI(), null
        );
    }

    /**
     * Consistent error response structure returned for all API errors.
     *
     * @param timestamp   when the error occurred
     * @param status      HTTP status code
     * @param error       machine-readable error code
     * @param message     human-readable description
     * @param path        the request URI
     * @param fieldErrors field-level validation errors (null when not applicable)
     */
    public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors
    ) {}
}
