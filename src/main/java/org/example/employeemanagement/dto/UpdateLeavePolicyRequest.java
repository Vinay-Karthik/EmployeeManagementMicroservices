package org.example.employeemanagement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateLeavePolicyRequest {

    @NotNull(message = "Annual allowance is required")
    @DecimalMin(value = "0.00", message = "Annual allowance must be non-negative")
    private BigDecimal annualAllowance;

    @NotNull(message = "Paid flag is required")
    private Boolean paid;

    @NotNull(message = "Carry-forward max is required")
    @DecimalMin(value = "0.00", message = "Carry-forward max must be non-negative")
    private BigDecimal carryForwardMax;

    @NotNull(message = "Requires approval flag is required")
    private Boolean requiresApproval;
}
