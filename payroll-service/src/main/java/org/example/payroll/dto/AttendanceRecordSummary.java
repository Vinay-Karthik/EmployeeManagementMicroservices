package org.example.payroll.dto;

import org.example.payroll.entity.AttendanceStatus;

import java.time.LocalDate;

public record AttendanceRecordSummary(
        Long id,
        Long employeeId,
        LocalDate date,
        AttendanceStatus status,
        Integer overtimeMinutes
) {
}
