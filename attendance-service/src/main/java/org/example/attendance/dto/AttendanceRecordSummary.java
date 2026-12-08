package org.example.attendance.dto;

import org.example.attendance.entity.AttendanceStatus;

import java.time.LocalDate;

public record AttendanceRecordSummary(
        Long id,
        Long employeeId,
        LocalDate date,
        AttendanceStatus status,
        Integer overtimeMinutes
) {
}
