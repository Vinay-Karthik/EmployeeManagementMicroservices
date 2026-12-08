package org.example.employeemanagement.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import org.example.employeemanagement.entity.LeaveStatus;
import org.example.employeemanagement.entity.LeaveType;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@AllArgsConstructor
public class LeaveDecisionEvent {

    private Long leaveRequestId;
    private Long employeeId;
    private String employeeName;
    private String employeeEmail;
    private LeaveType leaveType;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal totalDays;
    private LeaveStatus status;
    private String approverName;
    private String decisionNotes;
}
