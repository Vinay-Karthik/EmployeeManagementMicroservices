package org.example.employeemanagement.dto;

import lombok.*;
import org.example.employeemanagement.entity.LeaveStatus;
import org.example.employeemanagement.entity.LeaveType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeaveRequestDto {

    private Long id;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private Long departmentId;
    private String departmentName;
    private LeaveType leaveType;
    private LocalDate startDate;
    private LocalDate endDate;
    private boolean halfDay;
    private BigDecimal totalDays;
    private String reason;
    private LeaveStatus status;
    private Long approverId;
    private String approverName;
    private String approverRole;
    private String decisionNotes;
    private Instant decidedAt;
    private Instant createdAt;
}
