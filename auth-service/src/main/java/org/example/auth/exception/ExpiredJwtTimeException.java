package org.example.auth.exception;

public class ExpiredJwtTimeException extends RuntimeException {
    public ExpiredJwtTimeException(String message) {
        super(message);
    }
}
