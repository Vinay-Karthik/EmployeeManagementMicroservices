package org.example.employeemanagement.gateway;

import org.example.employeemanagement.entity.LeaveType;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public interface LeaveGateway {

    boolean hasLeaveRequestsForEmployee(Long employeeId);

    void deleteBalancesByEmployeeId(Long employeeId);

    Set<Long> findApprovedLeaveEmployeeIdsOnDate(LocalDate date);

    Set<LeaveType> findUnpaidLeaveTypes();

    List<LeaveRequestSummary> findApprovedLeavesOverlapping(LocalDate startDate, LocalDate endDate);
}
