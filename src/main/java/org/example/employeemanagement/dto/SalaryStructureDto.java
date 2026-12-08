package org.example.employeemanagement.dto;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SalaryStructureDto {

    private Long id;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private BigDecimal baseSalary;
    private BigDecimal hra;
    private BigDecimal allowances;
    private BigDecimal standardDeductions;
    private BigDecimal taxRatePercent;
    private BigDecimal overtimeHourlyRate;
    private LocalDate effectiveFrom;
}
