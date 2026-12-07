package com.banktx.banktx.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private ResponseEntity<Map<String, Object>> body(HttpStatus status, String category, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("timestamp", Instant.now().toString());
        m.put("status", status.value());
        m.put("errorCategory", category);
        m.put("message", message);
        return ResponseEntity.status(status).body(m);
    }

    @ExceptionHandler(AccountNotFoundException.class)
    public ResponseEntity<Map<String, Object>> notFound(AccountNotFoundException e) {
        log.warn("account not found: {}", e.getMessage());
        return body(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", e.getMessage());
    }

    @ExceptionHandler(InvalidTransactionException.class)
    public ResponseEntity<Map<String, Object>> invalid(InvalidTransactionException e) {
        log.warn("invalid request: {}", e.getMessage());
        return body(HttpStatus.BAD_REQUEST, "VALIDATION", e.getMessage());
    }

    @ExceptionHandler(InsufficientBalanceException.class)
    public ResponseEntity<Map<String, Object>> insufficient(InsufficientBalanceException e) {
        log.warn("insufficient balance: {}", e.getMessage());
        return body(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_BALANCE", e.getMessage());
    }

    @ExceptionHandler(DuplicateTransactionException.class)
    public ResponseEntity<Map<String, Object>> duplicate(DuplicateTransactionException e) {
        log.info("duplicate transaction ignored: {}", e.getMessage());
        return body(HttpStatus.CONFLICT, "DUPLICATE", e.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> badJson(HttpMessageNotReadableException e) {
        log.warn("unreadable request body");
        return body(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Request body is missing or not valid JSON");
    }

        @ExceptionHandler(DuplicateAccountException.class)
    public ResponseEntity<Map<String, Object>> duplicateAccount(DuplicateAccountException e) {
        log.warn("duplicate account: {}", e.getMessage());
        return body(HttpStatus.CONFLICT, "DUPLICATE_ACCOUNT", e.getMessage());
    }

    // Last resort: never leak a stack trace to the client
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> unexpected(Exception e) {
        log.error("unexpected error", e);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "Something went wrong on the server");
    }
}