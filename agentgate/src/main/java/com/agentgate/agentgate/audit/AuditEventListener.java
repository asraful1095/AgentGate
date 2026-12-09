package com.agentgate.agentgate.audit;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Observer that persists audit events after the publishing transaction
 * commits (or immediately when there is none), so a rolled-back approval
 * change is never audited as if it happened.
 */
@Component
public class AuditEventListener {

    private final AuditWriter writer;

    public AuditEventListener(AuditWriter writer) {
        this.writer = writer;
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void on(AuditEvent event) {
        writer.submit(event);
    }
}
