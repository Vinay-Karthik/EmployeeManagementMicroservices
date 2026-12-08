package org.example.employeemanagement.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Slf4j
public class LeaveDecisionEventListener {

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleLeaveDecision(LeaveDecisionEvent event) {
        log.info("Leave request {} {} for employee {} (type={}, {} to {}, notes={})",
                event.getLeaveRequestId(),
                event.getStatus(),
                event.getEmployeeId(),
                event.getLeaveType(),
                event.getStartDate(),
                event.getEndDate(),
                event.getDecisionNotes());
    }
}
