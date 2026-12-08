package org.example.employeemanagement.gateway.impl;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.entity.Attendance;
import org.example.employeemanagement.entity.AttendanceStatus;
import org.example.employeemanagement.entity.LeaveType;
import org.example.employeemanagement.gateway.AttendanceGateway;
import org.example.employeemanagement.gateway.AttendanceRecordSummary;
import org.example.employeemanagement.repository.AttendanceRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Transactional
public class LocalAttendanceGateway implements AttendanceGateway {

    private static final String LEAVE_ATTENDANCE_MARKER = "LEAVE_SYSTEM";

    private final AttendanceRepository attendanceRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean existsByEmployeeId(Long employeeId) {
        return attendanceRepository.existsByEmployeeId(employeeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttendanceRecordSummary> findByEmployeeIdAndDateBetween(Long employeeId, LocalDate from, LocalDate to) {
        return attendanceRepository.findByEmployeeIdAndDateBetween(employeeId, from, to).stream()
                .map(a -> new AttendanceRecordSummary(
                        a.getId(),
                        a.getEmployeeId(),
                        a.getDate(),
                        a.getStatus(),
                        a.getOvertimeMinutes()))
                .toList();
    }

    @Override
    public void syncApprovedLeave(Long employeeId, LeaveType leaveType, boolean halfDay, List<LocalDate> workingDates) {
        String note = "Approved " + leaveType;
        if (halfDay) {
            note = note + " (Half Day)";
        }

        for (LocalDate date : workingDates) {
            Optional<Attendance> existingOpt = attendanceRepository.findByEmployeeIdAndDate(employeeId, date);
            if (existingOpt.isEmpty()) {
                attendanceRepository.save(Attendance.builder()
                        .employeeId(employeeId)
                        .date(date)
                        .status(AttendanceStatus.ON_LEAVE)
                        .notes(note)
                        .markedBy(LEAVE_ATTENDANCE_MARKER)
                        .build());
            } else {
                Attendance existing = existingOpt.get();
                if (existing.getStatus() == AttendanceStatus.ABSENT || !halfDay) {
                    existing.setStatus(AttendanceStatus.ON_LEAVE);
                    existing.setNotes(note);
                    existing.setMarkedBy(LEAVE_ATTENDANCE_MARKER);
                    attendanceRepository.save(existing);
                }
            }
        }
    }

    @Override
    public void removeSyncedLeaveAttendance(Long employeeId, LocalDate startDate, LocalDate endDate) {
        List<Attendance> leaveAttendances = attendanceRepository.findByEmployeeIdAndDateBetweenAndStatus(
                employeeId,
                startDate,
                endDate,
                AttendanceStatus.ON_LEAVE);

        List<Attendance> toDelete = leaveAttendances.stream()
                .filter(a -> LEAVE_ATTENDANCE_MARKER.equals(a.getMarkedBy()))
                .toList();

        if (!toDelete.isEmpty()) {
            attendanceRepository.deleteAll(toDelete);
        }
    }
}
