package org.example.payroll.dto;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MonthlyPayrollResponse {

    private int year;
    private int month;
    private int generatedCount;
    private int skippedCount;
    private List<PayslipDto> payslips;
    private List<SkippedEmployeePayroll> skipped;

    public record SkippedEmployeePayroll(
            Long employeeId,
            String employeeName,
            String reason
    ) {
    }
}
