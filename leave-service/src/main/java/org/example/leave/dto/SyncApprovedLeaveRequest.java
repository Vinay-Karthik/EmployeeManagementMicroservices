package org.example.leave.dto;

import java.time.LocalDate;
import java.util.List;

public record SyncApprovedLeaveRequest(
        Long employeeId,
        String leaveType,
        boolean halfDay,
        List<LocalDate> workingDates
) {
}
