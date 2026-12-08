package org.example.employeemanagement.gateway;

import org.example.employeemanagement.entity.LeaveType;

import java.time.LocalDate;
import java.util.List;

public interface AttendanceGateway {

    boolean existsByEmployeeId(Long employeeId);

    List<AttendanceRecordSummary> findByEmployeeIdAndDateBetween(Long employeeId, LocalDate from, LocalDate to);

    void syncApprovedLeave(Long employeeId, LeaveType leaveType, boolean halfDay, List<LocalDate> workingDates);

    void removeSyncedLeaveAttendance(Long employeeId, LocalDate startDate, LocalDate endDate);
}
