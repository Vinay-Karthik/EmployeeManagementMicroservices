package org.example.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.example.notification.event.EmployeeCreatedEvent;
import org.example.notification.event.LeaveDecisionEvent;
import org.example.notification.event.PayslipGeneratedEvent;
import org.example.notification.listener.NotificationKafkaListener;
import org.example.notification.service.NotificationDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;

@SpringBootTest
@ActiveProfiles("test")
class NotificationListenerTest {

    @Autowired
    private NotificationKafkaListener listener;

    @Autowired
    private RecordMessageConverter converter;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoSpyBean
    private NotificationDispatcher dispatcher;

    @Test
    void deserializesAndDispatchesAllNotificationEvents() throws Exception {
        EmployeeCreatedEvent empEvent = new EmployeeCreatedEvent(10L, "alice", "Alice", "alice@example.com");
        String empJson = objectMapper.writeValueAsString(empEvent);
        Object convertedEmp = converter.toMessage(
                new ConsumerRecord<>("employee.created", 0, 0L, "10", empJson),
                null, null, EmployeeCreatedEvent.class).getPayload();
        assertThat(convertedEmp).isInstanceOf(EmployeeCreatedEvent.class);
        listener.handleEmployeeCreated((EmployeeCreatedEvent) convertedEmp);
        verify(dispatcher).sendWelcomeNotification(argThat(e ->
                e.getEmployeeId().equals(10L) && "alice@example.com".equals(e.getEmail())));

        LeaveDecisionEvent leaveEvent = LeaveDecisionEvent.builder()
                .leaveRequestId(25L)
                .employeeId(10L)
                .employeeName("Alice")
                .employeeEmail("alice@example.com")
                .leaveType("ANNUAL")
                .startDate(LocalDate.of(2025, 3, 10))
                .endDate(LocalDate.of(2025, 3, 12))
                .totalDays(new BigDecimal("3.0"))
                .status("APPROVED")
                .approverName("Admin")
                .decisionNotes("Enjoy")
                .build();
        String leaveJson = objectMapper.writeValueAsString(leaveEvent);
        Object convertedLeave = converter.toMessage(
                new ConsumerRecord<>("leave.decision", 0, 0L, "25", leaveJson),
                null, null, LeaveDecisionEvent.class).getPayload();
        assertThat(convertedLeave).isInstanceOf(LeaveDecisionEvent.class);
        listener.handleLeaveDecision((LeaveDecisionEvent) convertedLeave);
        verify(dispatcher).sendLeaveDecisionNotification(argThat(e ->
                e.getLeaveRequestId().equals(25L) && "APPROVED".equals(e.getStatus())));

        PayslipGeneratedEvent payslipEvent = PayslipGeneratedEvent.builder()
                .payslipId(99L)
                .employeeId(10L)
                .employeeName("Alice")
                .employeeEmail("alice@example.com")
                .year(2025)
                .month(3)
                .grossPay(new BigDecimal("5000.00"))
                .totalDeductions(new BigDecimal("500.00"))
                .netPay(new BigDecimal("4500.00"))
                .build();
        String payslipJson = objectMapper.writeValueAsString(payslipEvent);
        Object convertedPayslip = converter.toMessage(
                new ConsumerRecord<>("payslip.generated", 0, 0L, "99", payslipJson),
                null, null, PayslipGeneratedEvent.class).getPayload();
        assertThat(convertedPayslip).isInstanceOf(PayslipGeneratedEvent.class);
        listener.handlePayslipGenerated((PayslipGeneratedEvent) convertedPayslip);
        verify(dispatcher).sendPayslipNotification(argThat(e ->
                e.getPayslipId().equals(99L) && e.getNetPay().compareTo(new BigDecimal("4500.00")) == 0));
    }
}
