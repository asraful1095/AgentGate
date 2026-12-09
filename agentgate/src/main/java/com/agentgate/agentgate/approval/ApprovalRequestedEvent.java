package com.agentgate.agentgate.approval;

/** Observer event: a new approval is waiting. Notifiers react to it. */
public record ApprovalRequestedEvent(ApprovalRequest approval, String riskLevel) {
}
