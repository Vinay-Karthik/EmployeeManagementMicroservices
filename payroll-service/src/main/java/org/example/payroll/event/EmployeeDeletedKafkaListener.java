package org.example.payroll.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.payroll.service.PayrollService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class EmployeeDeletedKafkaListener {

    private final PayrollService payrollService;

    @KafkaListener(
            topics = "${topics.employee-deleted:employee.deleted}",
            groupId = "${spring.kafka.consumer.group-id:payroll-service}"
    )
    public void handleEmployeeDeleted(EmployeeDeletedEvent event) {
        if (event == null || event.getEmployeeId() == null) {
            return;
        }
        payrollService.deleteSalaryStructureByEmployeeId(event.getEmployeeId());
        log.info("Cleaned up salary structure for deleted employee {}", event.getEmployeeId());
    }
}
