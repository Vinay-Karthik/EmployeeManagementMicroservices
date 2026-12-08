package org.example.notification.service;

import lombok.extern.slf4j.Slf4j;
import org.example.notification.event.EmployeeCreatedEvent;
import org.example.notification.event.LeaveDecisionEvent;
import org.example.notification.event.PayslipGeneratedEvent;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class NotificationDispatcher {

    public void sendWelcomeNotification(EmployeeCreatedEvent event) {
        log.info("Welcome notification dispatched for employee id={}, username={}, name={}, email={}",
                event.getEmployeeId(), event.getUsername(), event.getName(), event.getEmail());
    }

    public void sendLeaveDecisionNotification(LeaveDecisionEvent event) {
        log.info("Leave decision notification dispatched: requestId={}, status={}, employeeId={}, email={}, type={}, {} to {}, approver={}, notes={}",
                event.getLeaveRequestId(),
                event.getStatus(),
                event.getEmployeeId(),
                event.getEmployeeEmail(),
                event.getLeaveType(),
                event.getStartDate(),
                event.getEndDate(),
                event.getApproverName(),
                event.getDecisionNotes());
    }

    public void sendPayslipNotification(PayslipGeneratedEvent event) {
        log.info("Payslip notification dispatched: payslipId={}, employeeId={}, email={}, period={}-{}, netPay={}",
                event.getPayslipId(),
                event.getEmployeeId(),
                event.getEmployeeEmail(),
                event.getYear(),
                event.getMonth(),
                event.getNetPay());
    }
}
