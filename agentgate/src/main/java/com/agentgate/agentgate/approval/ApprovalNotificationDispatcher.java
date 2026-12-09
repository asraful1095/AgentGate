package com.agentgate.agentgate.approval;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/** Fans an approval request out to every notifier bean after commit. */
@Component
public class ApprovalNotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(ApprovalNotificationDispatcher.class);

    private final List<ApprovalNotifier> notifiers;

    public ApprovalNotificationDispatcher(List<ApprovalNotifier> notifiers) {
        this.notifiers = notifiers;
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void on(ApprovalRequestedEvent event) {
        for (ApprovalNotifier notifier : notifiers) {
            try {
                notifier.notify(event);
            } catch (RuntimeException exception) {
                log.warn("Approval notifier {} failed: {}",
                        notifier.getClass().getSimpleName(), exception.getMessage());
            }
        }
    }
}
