package com.agentgate.agentgate.approval;

/** Observer: one channel that tells approvers about new requests. */
public interface ApprovalNotifier {

    void notify(ApprovalRequestedEvent event);
}
