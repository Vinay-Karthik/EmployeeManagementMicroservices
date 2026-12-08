package org.example.employeemanagement.dto;

import lombok.*;
import org.example.employeemanagement.entity.LeaveType;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeavePolicyDto {

    private Long id;
    private LeaveType leaveType;
    private BigDecimal annualAllowance;
    private boolean paid;
    private BigDecimal carryForwardMax;
    private boolean requiresApproval;
}
