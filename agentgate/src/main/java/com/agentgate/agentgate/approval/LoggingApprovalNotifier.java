package com.agentgate.agentgate.approval;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Always-on notifier: a structured log line approvers can alert on. */
@Component
public class LoggingApprovalNotifier implements ApprovalNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingApprovalNotifier.class);

    @Override
    public void notify(ApprovalRequestedEvent event) {
        ApprovalRequest a = event.approval();
        log.info("Approval required: id={} agent={} endUser={} tool={} expiresAt={}",
                a.id(), a.agentId(), a.endUserId(), a.toolName(), a.expiresAt());
    }
}
