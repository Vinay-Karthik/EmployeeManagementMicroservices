package org.example.payroll.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record UpsertSalaryStructureRequest(
        @NotNull(message = "Base salary is required")
        @DecimalMin(value = "0.01", message = "Base salary must be positive")
        BigDecimal baseSalary,

        @DecimalMin(value = "0.00", message = "HRA must be non-negative")
        BigDecimal hra,

        @DecimalMin(value = "0.00", message = "Allowances must be non-negative")
        BigDecimal allowances,

        @DecimalMin(value = "0.00", message = "Standard deductions must be non-negative")
        BigDecimal standardDeductions,

        @DecimalMin(value = "0.00", message = "Tax rate percent must be non-negative")
        @DecimalMax(value = "100.00", message = "Tax rate percent cannot exceed 100")
        BigDecimal taxRatePercent,

        @DecimalMin(value = "0.00", message = "Overtime hourly rate must be non-negative")
        BigDecimal overtimeHourlyRate,

        @NotNull(message = "Effective date is required")
        LocalDate effectiveFrom
) {
}
