package org.example.employeemanagement.gateway;

import org.example.employeemanagement.entity.AttendanceStatus;

import java.time.LocalDate;

public record AttendanceRecordSummary(
        Long id,
        Long employeeId,
        LocalDate date,
        AttendanceStatus status,
        Integer overtimeMinutes
) {
}
