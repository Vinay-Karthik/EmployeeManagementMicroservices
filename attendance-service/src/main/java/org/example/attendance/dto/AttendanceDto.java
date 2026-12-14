package org.example.attendance.dto;

import org.example.attendance.entity.AttendanceStatus;

import java.time.LocalDate;
import java.time.LocalTime;

public record AttendanceDto(
        Long attendance_id,
        Long employeeId,
        String employeeCode,
        String employeeName,
        String employeeEmail,
        Long departmentId,
        String departmentName,
        String departmentCode,
        LocalDate date,
        LocalTime checkIn,
        LocalTime checkOut,
        AttendanceStatus status,
        Integer workMinutes,
        Integer overtimeMinutes,
        String notes,
        String markedBy
) {
}
