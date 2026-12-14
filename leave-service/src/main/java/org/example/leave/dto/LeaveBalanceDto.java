package org.example.leave.dto;

import org.example.leave.entity.LeaveType;

import java.math.BigDecimal;

public record LeaveBalanceDto(
        Long id,
        LeaveType leaveType,
        BigDecimal allocatedDays,
        BigDecimal usedDays,
        BigDecimal pendingDays,
        BigDecimal remainingDays
) {
}
