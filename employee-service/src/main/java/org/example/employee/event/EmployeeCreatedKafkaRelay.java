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
public class EmployeeCreatedKafkaRelay {

    private final ObjectProvider<KafkaTemplate<String, EmployeeCreatedEvent>> kafkaTemplateProvider;

    @Value("${employee.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @Value("${topics.employee-created:employee.created}")
    private String employeeCreatedTopic;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEmployeeCreated(EmployeeCreatedEvent event) {
        if (!kafkaEnabled) {
            log.debug("Kafka publishing disabled; skipping event for employee {}", event.getEmployeeId());
            return;
        }
        KafkaTemplate<String, EmployeeCreatedEvent> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            log.warn("KafkaTemplate not available; skipping event for employee {}", event.getEmployeeId());
            return;
        }
        kafkaTemplate.send(employeeCreatedTopic, String.valueOf(event.getEmployeeId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish EmployeeCreatedEvent for employee {}: {}",
                                event.getEmployeeId(), ex.getMessage());
                    } else {
                        log.info("Published EmployeeCreatedEvent for employee {} to topic {}",
                                event.getEmployeeId(), employeeCreatedTopic);
                    }
                });
    }
}
