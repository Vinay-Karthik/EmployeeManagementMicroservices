package org.example.employeemanagement.dto;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeaveBalanceSummaryDto {

    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private int leaveYear;
    private List<LeaveBalanceDto> balances;
}
