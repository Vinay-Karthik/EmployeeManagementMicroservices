package org.example.attendance.dto;

import java.time.LocalDateTime;

public record ErrorResponse(
        LocalDateTime timestamp,
        int status,
        String error,
        String message,
        String traceId,
        String correlationId
) {
    public static ErrorResponse of(int status, String error, String message) {
        return new ErrorResponse(LocalDateTime.now(), status, error, message, null, null);
    }

    public static ErrorResponse of(int status, String error, String message, String traceId, String correlationId) {
        return new ErrorResponse(LocalDateTime.now(), status, error, message, traceId, correlationId);
    }
}
