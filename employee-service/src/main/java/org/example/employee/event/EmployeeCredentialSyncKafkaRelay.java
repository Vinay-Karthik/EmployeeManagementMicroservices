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
public class EmployeeCredentialSyncKafkaRelay {

    private final ObjectProvider<KafkaTemplate<String, Object>> kafkaTemplateProvider;

    @Value("${employee.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @Value("${topics.employee-credential-sync:employee.credential-sync}")
    private String credentialSyncTopic;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCredentialSync(EmployeeCredentialSyncEvent event) {
        if (!kafkaEnabled) {
            log.debug("Kafka publishing disabled; skipping employee.credential-sync event for subjectId {}",
                    event.getSubjectId());
            return;
        }
        KafkaTemplate<String, Object> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            log.warn("KafkaTemplate not available; skipping employee.credential-sync event for subjectId {}",
                    event.getSubjectId());
            return;
        }
        kafkaTemplate.send(credentialSyncTopic, String.valueOf(event.getSubjectId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish EmployeeCredentialSyncEvent for subjectId {}: {}",
                                event.getSubjectId(), ex.getMessage());
                    } else {
                        log.info("Published EmployeeCredentialSyncEvent for subjectId {} (tokenVersion={}) to topic {}",
                                event.getSubjectId(), event.getTokenVersion(), credentialSyncTopic);
                    }
                });
    }
}
