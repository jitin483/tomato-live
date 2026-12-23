package com.tomatolive.web;

import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    /** Matched by name so that services without these libraries need no dependency. */
    private static final Set<String> UNAVAILABLE =
            Set.of("KafkaException", "RedisConnectionFailureException", "WebClientRequestException");

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Object> api(ApiException e, HttpServletRequest r) {
        return build(e.status(), e.code(), e.getMessage(), r, e);
    }
    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<Object> constraint(ConstraintViolationException e, HttpServletRequest r) {
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed", r, e);
    }
    @ExceptionHandler(EntityNotFoundException.class)
    ResponseEntity<Object> missing(EntityNotFoundException e, HttpServletRequest r) {
        return build(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found", r, e);
    }
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<Object> state(IllegalStateException e, HttpServletRequest r) {
        return build(HttpStatus.CONFLICT, "INVALID_STATE", "The operation is not allowed now", r, e);
    }
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> denied(AccessDeniedException e, HttpServletRequest r) {
        return build(HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied", r, e);
    }
    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> unauthenticated(AuthenticationException e, HttpServletRequest r) {
        return build(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required", r, e);
    }
    @ExceptionHandler({DataIntegrityViolationException.class, OptimisticLockingFailureException.class})
    ResponseEntity<Object> conflict(Exception e, HttpServletRequest r) {
        return build(HttpStatus.CONFLICT, "CONFLICT", "The request conflicts with existing data", r, e);
    }
    @ExceptionHandler(TimeoutException.class)
    ResponseEntity<Object> timeout(TimeoutException e, HttpServletRequest r) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "TIMEOUT", "A dependency timed out", r, e);
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception e, HttpServletRequest r) {
        if (UNAVAILABLE.contains(e.getClass().getSimpleName())) {
            return build(HttpStatus.SERVICE_UNAVAILABLE, "DEPENDENCY_UNAVAILABLE", "Please retry later", r, e);
        }
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected error", r, e);
    }
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        List<String> details = e instanceof MethodArgumentNotValidException invalid
                ? invalid.getBindingResult().getFieldErrors().stream()
                        .map(f -> f.getField() + ": " + f.getDefaultMessage()).toList()
                : List.of();
        var servlet = ((ServletWebRequest) request).getRequest();
        String code = status.is4xxClientError() ? "BAD_REQUEST" : "INTERNAL_ERROR";
        return new ResponseEntity<>(ApiErrors.of(status, code, "Request could not be processed", servlet, details),
                headers, status);
    }
    private ResponseEntity<Object> build(HttpStatus status, String code, String message,
                                         HttpServletRequest request, Exception e) {
        if (status.is5xxServerError()) log.error("Request failed: {}", code, e);
        else log.warn("Request rejected: {} {}", code, e.toString());
        return ResponseEntity.status(status).body(ApiErrors.of(status, code, message, request, List.of()));
    }
}
