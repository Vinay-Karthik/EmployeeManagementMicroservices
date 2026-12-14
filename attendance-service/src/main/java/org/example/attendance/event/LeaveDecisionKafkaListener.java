package org.example.attendance.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.attendance.dto.SyncApprovedLeaveRequest;
import org.example.attendance.service.AttendanceService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class LeaveDecisionKafkaListener {

    private final AttendanceService attendanceService;

    @KafkaListener(
            topics = "${topics.leave-decision:leave.decision}",
            groupId = "${spring.kafka.consumer.group-id:attendance-service}"
    )
    public void handleLeaveDecision(LeaveDecisionEvent event) {
        if (event == null || event.getEmployeeId() == null || event.getStatus() == null) {
            return;
        }
        if ("APPROVED".equalsIgnoreCase(event.getStatus())) {
            if (event.getWorkingDates() == null || event.getWorkingDates().isEmpty()) {
                log.warn("Approved leave event {} has no workingDates; skipping attendance sync",
                        event.getLeaveRequestId());
                return;
            }
            attendanceService.syncApprovedLeave(SyncApprovedLeaveRequest.builder()
                    .employeeId(event.getEmployeeId())
                    .leaveType(event.getLeaveType())
                    .halfDay(event.isHalfDay())
                    .workingDates(event.getWorkingDates())
                    .build());
            log.info("Synced approved leave request {} to attendance for employee {}",
                    event.getLeaveRequestId(), event.getEmployeeId());
        } else if ("CANCELLED".equalsIgnoreCase(event.getStatus())) {
            if (event.getStartDate() != null && event.getEndDate() != null) {
                attendanceService.removeSyncedLeaveAttendance(
                        event.getEmployeeId(), event.getStartDate(), event.getEndDate());
                log.info("Removed synced leave attendance for cancelled request {} (employee {})",
                        event.getLeaveRequestId(), event.getEmployeeId());
            }
        }
    }
}
