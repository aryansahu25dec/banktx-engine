package com.banktx.banktx.exception;

public class DuplicateAccountException extends RuntimeException {
    public DuplicateAccountException(String message) { super(message); }
}
