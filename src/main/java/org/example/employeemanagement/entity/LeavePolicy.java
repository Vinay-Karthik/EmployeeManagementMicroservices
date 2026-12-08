package org.example.employeemanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;

@Entity
@Table(
        name = "leave_policies",
        uniqueConstraints = @UniqueConstraint(name = "uk_leave_policies_type", columnNames = "leave_type")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class LeavePolicy extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "leave_type", nullable = false, unique = true, length = 30)
    private LeaveType leaveType;

    @Column(name = "annual_allowance", nullable = false, precision = 5, scale = 2)
    private BigDecimal annualAllowance;

    @Column(name = "paid", nullable = false)
    @Builder.Default
    private boolean paid = true;

    @Column(name = "carry_forward_max", nullable = false, precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal carryForwardMax = BigDecimal.ZERO;

    @Column(name = "requires_approval", nullable = false)
    @Builder.Default
    private boolean requiresApproval = true;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LeavePolicy other)) return false;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
