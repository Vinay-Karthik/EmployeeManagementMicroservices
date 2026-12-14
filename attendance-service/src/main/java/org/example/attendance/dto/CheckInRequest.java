package org.example.attendance.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.time.LocalTime;

public record CheckInRequest(
        @NotNull(message = "Employee ID is required")
        @Positive(message = "Employee ID must be positive")
        Long employeeId,

        @NotNull(message = "Attendance date is required")
        LocalDate date,

        @NotNull(message = "Check-in time is required")
        LocalTime checkIn
) {
}
