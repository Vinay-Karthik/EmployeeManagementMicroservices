package org.example.payroll.dto;

import org.example.payroll.entity.LeaveStatus;
import org.example.payroll.entity.LeaveType;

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
