package org.example.employeemanagement.gateway;

import org.example.employeemanagement.entity.LeaveStatus;
import org.example.employeemanagement.entity.LeaveType;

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
