package org.example.payroll.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record PayslipDto(
        Long id,
        int year,
        int month,
        Long employeeId,
        String employeeCode,
        String employeeName,
        String departmentName,
        int workingDaysInMonth,
        int activeWorkingDays,
        BigDecimal presentDays,
        BigDecimal absentDays,
        BigDecimal unpaidLeaveDays,
        BigDecimal overtimeHours,
        BigDecimal baseSalary,
        BigDecimal proratedBaseSalary,
        BigDecimal hra,
        BigDecimal allowances,
        BigDecimal overtimePay,
        BigDecimal grossPay,
        BigDecimal unpaidDeduction,
        BigDecimal standardDeductions,
        BigDecimal taxAmount,
        BigDecimal totalDeductions,
        BigDecimal netPay,
        String generatedBy,
        Instant generatedAt
) {
}
