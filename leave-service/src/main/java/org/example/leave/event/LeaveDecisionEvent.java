package org.example.leave.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.leave.entity.LeaveStatus;
import org.example.leave.entity.LeaveType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveDecisionEvent {

    private Long leaveRequestId;
    private Long employeeId;
    private String employeeName;
    private String employeeEmail;
    private LeaveType leaveType;
    private LocalDate startDate;
    private LocalDate endDate;
    private boolean halfDay;
    private List<LocalDate> workingDates;
    private BigDecimal totalDays;
    private LeaveStatus status;
    private String approverName;
    private String decisionNotes;
}
