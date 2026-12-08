package org.example.employeemanagement.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceSummaryDto {

    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private int year;
    private int month;
    private int workingDaysInMonth;
    private long presentDays;
    private long lateDays;
    private long halfDays;
    private long absentDays;
    private long onLeaveDays;
    private long holidayDays;
    private long totalWorkMinutes;
    private long totalOvertimeMinutes;
}
