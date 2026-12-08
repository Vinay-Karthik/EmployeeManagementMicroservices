package org.example.employeemanagement.dto;

import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PayslipDto {

    private Long id;
    private int year;
    private int month;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private String departmentName;
    private int workingDaysInMonth;
    private int activeWorkingDays;
    private BigDecimal presentDays;
    private BigDecimal absentDays;
    private BigDecimal unpaidLeaveDays;
    private BigDecimal overtimeHours;
    private BigDecimal baseSalary;
    private BigDecimal proratedBaseSalary;
    private BigDecimal hra;
    private BigDecimal allowances;
    private BigDecimal overtimePay;
    private BigDecimal grossPay;
    private BigDecimal unpaidDeduction;
    private BigDecimal standardDeductions;
    private BigDecimal taxAmount;
    private BigDecimal totalDeductions;
    private BigDecimal netPay;
    private String generatedBy;
    private Instant generatedAt;
}
