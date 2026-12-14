package org.example.auth.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.auth.service.CredentialSyncService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class EmployeeAuthKafkaListener {

    private final CredentialSyncService credentialSyncService;

    @KafkaListener(
            topics = "${topics.employee-credential-sync:employee.credential-sync}",
            groupId = "${spring.kafka.consumer.group-id:auth-service}"
    )
    public void handleCredentialSync(EmployeeCredentialSyncEvent event) {
        if (event == null || event.getSubjectId() == null) {
            return;
        }
        credentialSyncService.upsertFromEvent(event);
        log.info("Processed EmployeeCredentialSyncEvent for subjectId {} (tokenVersion={})",
                event.getSubjectId(), event.getTokenVersion());
    }

    @KafkaListener(
            topics = "${topics.employee-deleted:employee.deleted}",
            groupId = "${spring.kafka.consumer.group-id:auth-service}"
    )
    public void handleEmployeeDeleted(EmployeeDeletedEvent event) {
        if (event == null || event.getEmployeeId() == null) {
            return;
        }
        credentialSyncService.deleteBySubjectId(event.getEmployeeId());
        log.info("Deleted credentials for deleted employee {}", event.getEmployeeId());
    }
}
