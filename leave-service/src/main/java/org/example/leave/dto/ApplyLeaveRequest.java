package org.example.leave.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.example.leave.entity.LeaveType;

import java.time.LocalDate;

public record ApplyLeaveRequest(
        @Positive(message = "Employee ID must be positive")
        Long employeeId,

        @NotNull(message = "Leave type is required")
        LeaveType leaveType,

        @NotNull(message = "Start date is required")
        LocalDate startDate,

        @NotNull(message = "End date is required")
        LocalDate endDate,

        boolean halfDay,

        @Size(max = 500, message = "Reason must not exceed 500 characters")
        String reason
) {
}
