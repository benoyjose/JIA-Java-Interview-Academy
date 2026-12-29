package com.jia.academy.security;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.ErrorResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException exception) {
        int status = exception.getStatusCode().value();
        String message = status >= 500 ? "An unexpected server error occurred."
                : exception.getReason() == null ? "The request could not be completed." : exception.getReason();
        return ResponseEntity.status(status).body(ApiErrorResponse.body(ApiErrorResponse.codeFor(status), message));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException exception) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.computeIfAbsent(error.getField(), key -> new java.util.ArrayList<>()).add(error.getDefaultMessage()));
        return ResponseEntity.unprocessableEntity().body(
                ApiErrorResponse.body("VALIDATION_ERROR", "The request contains invalid fields.", errors));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(ApiErrorResponse.body("BAD_REQUEST", "The request body is invalid."));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiErrorResponse.body("FORBIDDEN", "You do not have permission to perform this action."));
    }

    @ExceptionHandler(ErrorResponseException.class)
    ResponseEntity<Map<String, Object>> handleErrorResponse(ErrorResponseException exception) {
        int status = exception.getStatusCode().value();
        if (status >= 500) log.error("Request failed with status {}", status, exception);
        String message = status >= 500 ? "An unexpected server error occurred."
                : "The request could not be completed.";
        return ResponseEntity.status(status).body(ApiErrorResponse.body(ApiErrorResponse.codeFor(status), message));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> handleUnexpected(Exception exception) {
        log.error("Unhandled request failure", exception);
        return ResponseEntity.internalServerError()
                .body(ApiErrorResponse.body("INTERNAL_ERROR", "An unexpected server error occurred."));
    }
}
