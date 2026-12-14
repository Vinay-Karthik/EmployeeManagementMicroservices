package org.example.leave.dto;

import org.example.leave.entity.LeaveStatus;
import org.example.leave.entity.LeaveType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record LeaveRequestDto(
        Long id,
        Long employeeId,
        String employeeCode,
        String employeeName,
        Long departmentId,
        String departmentName,
        LeaveType leaveType,
        LocalDate startDate,
        LocalDate endDate,
        boolean halfDay,
        BigDecimal totalDays,
        String reason,
        LeaveStatus status,
        Long approverId,
        String approverName,
        String approverRole,
        String decisionNotes,
        Instant decidedAt,
        Instant createdAt
) {
}
