package org.example.leave.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.leave.service.LeaveService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class EmployeeDeletedKafkaListener {

    private final LeaveService leaveService;

    @KafkaListener(
            topics = "${topics.employee-deleted:employee.deleted}",
            groupId = "${spring.kafka.consumer.group-id:leave-service}"
    )
    public void handleEmployeeDeleted(EmployeeDeletedEvent event) {
        if (event == null || event.getEmployeeId() == null) {
            return;
        }
        leaveService.deleteBalancesByEmployeeId(event.getEmployeeId());
        log.info("Cleaned up leave balances for deleted employee {}", event.getEmployeeId());
    }
}
