package org.example.employeemanagement.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Slf4j
public class PayslipGeneratedEventListener {

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePayslipGenerated(PayslipGeneratedEvent event) {
        log.info("Payslip {} generated for employee {} ({}-{}, netPay={})",
                event.getPayslipId(),
                event.getEmployeeId(),
                event.getYear(),
                event.getMonth(),
                event.getNetPay());
    }
}
