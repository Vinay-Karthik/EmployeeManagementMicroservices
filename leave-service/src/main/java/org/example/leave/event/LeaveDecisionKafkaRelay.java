package org.example.leave.event;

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
public class LeaveDecisionKafkaRelay {

    private final ObjectProvider<KafkaTemplate<String, LeaveDecisionEvent>> kafkaTemplateProvider;

    @Value("${leave.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @Value("${topics.leave-decision:leave.decision}")
    private String leaveDecisionTopic;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onLeaveDecision(LeaveDecisionEvent event) {
        if (!kafkaEnabled) {
            log.debug("Kafka publishing disabled; skipping event for leaveRequest {}", event.getLeaveRequestId());
            return;
        }
        KafkaTemplate<String, LeaveDecisionEvent> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            log.warn("KafkaTemplate not available; skipping event for leaveRequest {}", event.getLeaveRequestId());
            return;
        }
        kafkaTemplate.send(leaveDecisionTopic, String.valueOf(event.getLeaveRequestId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish LeaveDecisionEvent for request {}: {}",
                                event.getLeaveRequestId(), ex.getMessage());
                    } else {
                        log.info("Published LeaveDecisionEvent for request {} ({}) to topic {}",
                                event.getLeaveRequestId(), event.getStatus(), leaveDecisionTopic);
                    }
                });
    }
}
