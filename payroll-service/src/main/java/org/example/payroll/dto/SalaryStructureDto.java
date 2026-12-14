package org.example.payroll.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SalaryStructureDto(
        Long id,
        Long employeeId,
        String employeeCode,
        String employeeName,
        BigDecimal baseSalary,
        BigDecimal hra,
        BigDecimal allowances,
        BigDecimal standardDeductions,
        BigDecimal taxRatePercent,
        BigDecimal overtimeHourlyRate,
        LocalDate effectiveFrom
) {
}
