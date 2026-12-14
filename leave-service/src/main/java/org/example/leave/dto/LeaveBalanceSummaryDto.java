package org.example.leave.dto;

import java.util.List;

public record LeaveBalanceSummaryDto(
        Long employeeId,
        String employeeCode,
        String employeeName,
        int leaveYear,
        List<LeaveBalanceDto> balances
) {
}
