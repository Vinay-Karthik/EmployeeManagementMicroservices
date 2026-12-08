package org.example.employeemanagement.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpsertSalaryStructureRequest {

    @NotNull(message = "Base salary is required")
    @DecimalMin(value = "0.01", message = "Base salary must be positive")
    private BigDecimal baseSalary;

    @DecimalMin(value = "0.00", message = "HRA must be non-negative")
    private BigDecimal hra;

    @DecimalMin(value = "0.00", message = "Allowances must be non-negative")
    private BigDecimal allowances;

    @DecimalMin(value = "0.00", message = "Standard deductions must be non-negative")
    private BigDecimal standardDeductions;

    @DecimalMin(value = "0.00", message = "Tax rate percent must be non-negative")
    @DecimalMax(value = "100.00", message = "Tax rate percent cannot exceed 100")
    private BigDecimal taxRatePercent;

    @DecimalMin(value = "0.00", message = "Overtime hourly rate must be non-negative")
    private BigDecimal overtimeHourlyRate;

    @NotNull(message = "Effective date is required")
    private LocalDate effectiveFrom;
}
