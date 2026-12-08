package org.example.employeemanagement.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
@AllArgsConstructor
public class PayslipGeneratedEvent {

    private Long payslipId;
    private Long employeeId;
    private String employeeName;
    private String employeeEmail;
    private int year;
    private int month;
    private BigDecimal grossPay;
    private BigDecimal totalDeductions;
    private BigDecimal netPay;
}
