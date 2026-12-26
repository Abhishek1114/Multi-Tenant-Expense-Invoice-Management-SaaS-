package com.yourapp.expenseinvoice.common.exception;

import io.micrometer.core.instrument.MeterRegistry;
import com.yourapp.expenseinvoice.billing.QuotaExceededException;
import com.yourapp.expenseinvoice.ratelimit.RateLimitedException;
import com.yourapp.expenseinvoice.tenant.TenantContext;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import jakarta.validation.ConstraintViolationException;

import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * One uniform error format for the whole API: RFC 7807 ProblemDetail
 * (Content-Type: application/problem+json) with extra "code" and "timestamp" properties.
 * Internal details (SQL, stack traces) are never returned to the client.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final MeterRegistry metrics;

    public GlobalExceptionHandler(MeterRegistry metrics) {
        this.metrics = metrics;
    }

    @ExceptionHandler(RateLimitedException.class)
    public ResponseEntity<ProblemDetail> handleRateLimited(RateLimitedException ex) {
        return ResponseEntity.status(ex.getStatus())
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(problem(ex.getStatus(), ex.getStatus().getReasonPhrase(), ex.getMessage(), ex.getCode()));
    }

    @ExceptionHandler(QuotaExceededException.class)
    public ProblemDetail handleQuota(QuotaExceededException ex) {
        metrics.counter("app.tenant.quota_exceeded",
                "tenant", TenantContext.current().map(Object::toString).orElse("none")).increment();
        return handleApiException(ex);
    }

    // ---- Bean-validation on @RequestBody ----
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {

        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
            .map(fe -> Map.of(
                "field", fe.getField(),
                "message", fe.getDefaultMessage() == null ? "invalid" : fe.getDefaultMessage()))
            .toList();

        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "Validation failed",
            "One or more fields are invalid.", "VALIDATION_ERROR");
        pd.setProperty("errors", errors);
        return handleExceptionInternal(ex, pd, headers, status, request);
    }

    // ---- Bean-validation on @RequestParam / @PathVariable (@Validated controllers) ----
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        List<Map<String, String>> errors = ex.getConstraintViolations().stream()
            .map(v -> Map.of("field", v.getPropertyPath().toString(), "message", v.getMessage()))
            .toList();
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "Validation failed",
            "One or more parameters are invalid.", "VALIDATION_ERROR");
        pd.setProperty("errors", errors);
        return pd;
    }

    // ---- Our own domain exceptions (404 / 409 / 422 ...) ----
    @ExceptionHandler(ApiException.class)
    public ProblemDetail handleApiException(ApiException ex) {
        return problem(ex.getStatus(), ex.getStatus().getReasonPhrase(), ex.getMessage(), ex.getCode());
    }

    // ---- Optimistic locking: someone else changed the row first ----
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
        log.warn("Optimistic locking failure: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "Conflict",
            "The resource was modified by another request. Reload and retry.", "OPTIMISTIC_LOCK");
    }

    // ---- DB constraint violations (unique, FK): generic message, details only in logs ----
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return problem(HttpStatus.CONFLICT, "Conflict",
            "The request conflicts with existing data.", "DATA_INTEGRITY");
    }

    // ---- @PreAuthorize failures thrown inside controllers ----
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return problem(HttpStatus.FORBIDDEN, "Forbidden",
            "You do not have permission to perform this action.", "ACCESS_DENIED");
    }

    // ---- Anything unexpected ----
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error",
            "An unexpected error occurred.", "INTERNAL_ERROR");
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail, String code) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        pd.setProperty("code", code);
        pd.setProperty("timestamp", Instant.now().toString());
        return pd;
    }
}
