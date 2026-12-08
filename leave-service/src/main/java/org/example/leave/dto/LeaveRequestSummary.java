package org.example.leave.dto;

import org.example.leave.entity.LeaveStatus;
import org.example.leave.entity.LeaveType;

import java.time.LocalDate;

public record LeaveRequestSummary(
        Long id,
        Long employeeId,
        LeaveType leaveType,
        LocalDate startDate,
        LocalDate endDate,
        boolean halfDay,
        LeaveStatus status
) {
}
