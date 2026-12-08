package org.example.payroll.event;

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
public class PayslipGeneratedKafkaRelay {

    private final ObjectProvider<KafkaTemplate<String, PayslipGeneratedEvent>> kafkaTemplateProvider;

    @Value("${payroll.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @Value("${topics.payslip-generated:payslip.generated}")
    private String payslipGeneratedTopic;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPayslipGenerated(PayslipGeneratedEvent event) {
        if (!kafkaEnabled) {
            log.debug("Kafka publishing disabled; skipping event for payslip {}", event.getPayslipId());
            return;
        }
        KafkaTemplate<String, PayslipGeneratedEvent> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            log.warn("KafkaTemplate not available; skipping event for payslip {}", event.getPayslipId());
            return;
        }
        kafkaTemplate.send(payslipGeneratedTopic, String.valueOf(event.getPayslipId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish PayslipGeneratedEvent for payslip {}: {}",
                                event.getPayslipId(), ex.getMessage());
                    } else {
                        log.info("Published PayslipGeneratedEvent for payslip {} ({}-{}) to topic {}",
                                event.getPayslipId(), event.getYear(), event.getMonth(), payslipGeneratedTopic);
                    }
                });
    }
}
