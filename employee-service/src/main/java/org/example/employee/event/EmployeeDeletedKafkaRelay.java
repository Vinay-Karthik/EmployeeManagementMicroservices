package org.example.employee.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class EmployeeDeletedKafkaRelay {

    private final ObjectProvider<KafkaTemplate<String, Object>> kafkaTemplateProvider;

    @Value("${employee.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @Value("${topics.employee-deleted:employee.deleted}")
    private String employeeDeletedTopic;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEmployeeDeleted(EmployeeDeletedEvent event) {
        if (!kafkaEnabled) {
            log.debug("Kafka publishing disabled; skipping employee.deleted event for employee {}",
                    event.getEmployeeId());
            return;
        }
        KafkaTemplate<String, Object> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            log.warn("KafkaTemplate not available; skipping employee.deleted event for employee {}",
                    event.getEmployeeId());
            return;
        }
        kafkaTemplate.send(employeeDeletedTopic, String.valueOf(event.getEmployeeId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish EmployeeDeletedEvent for employee {}: {}",
                                event.getEmployeeId(), ex.getMessage());
                    } else {
                        log.info("Published EmployeeDeletedEvent for employee {} to topic {}",
                                event.getEmployeeId(), employeeDeletedTopic);
                    }
                });
    }
}
