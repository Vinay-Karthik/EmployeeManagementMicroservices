package org.example.leave.dto;

import lombok.*;
import org.example.leave.entity.LeaveType;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeaveBalanceDto {

    private Long id;
    private LeaveType leaveType;
    private BigDecimal allocatedDays;
    private BigDecimal usedDays;
    private BigDecimal pendingDays;
    private BigDecimal remainingDays;
}
