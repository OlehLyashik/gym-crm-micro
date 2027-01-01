package com.epam.gym.workload;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class WorkloadEventListener {

    private final TrainerWorkloadClient client;

    public WorkloadEventListener(TrainerWorkloadClient client) {
        this.client = client;
    }

    /** Only committed changes are reported: a rolled back training never reaches the other service. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(WorkloadEvent event) {
        client.send(event);
    }
}
