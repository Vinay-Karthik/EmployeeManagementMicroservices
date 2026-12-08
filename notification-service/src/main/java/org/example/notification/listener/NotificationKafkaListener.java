package org.example.notification.listener;

import lombok.RequiredArgsConstructor;
import org.example.notification.event.EmployeeCreatedEvent;
import org.example.notification.event.LeaveDecisionEvent;
import org.example.notification.event.PayslipGeneratedEvent;
import org.example.notification.service.NotificationDispatcher;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class NotificationKafkaListener {

    private final NotificationDispatcher dispatcher;

    @KafkaListener(topics = "${topics.employee-created:employee.created}")
    public void handleEmployeeCreated(EmployeeCreatedEvent event) {
        dispatcher.sendWelcomeNotification(event);
    }

    @KafkaListener(topics = "${topics.leave-decision:leave.decision}")
    public void handleLeaveDecision(LeaveDecisionEvent event) {
        dispatcher.sendLeaveDecisionNotification(event);
    }

    @KafkaListener(topics = "${topics.payslip-generated:payslip.generated}")
    public void handlePayslipGenerated(PayslipGeneratedEvent event) {
        dispatcher.sendPayslipNotification(event);
    }
}
