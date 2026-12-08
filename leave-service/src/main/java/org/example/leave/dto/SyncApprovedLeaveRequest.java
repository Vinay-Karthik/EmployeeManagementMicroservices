package org.example.leave.dto;

import lombok.*;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SyncApprovedLeaveRequest {
    private Long employeeId;
    private String leaveType;
    private boolean halfDay;
    private List<LocalDate> workingDates;
}
