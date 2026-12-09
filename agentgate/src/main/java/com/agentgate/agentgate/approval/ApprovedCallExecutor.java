package com.agentgate.agentgate.approval;

import java.util.Map;

/**
 * Port implemented by the gateway: runs an approved call through the
 * remaining guards and the downstream tool. Keeps the approval module free
 * of any dependency on the gateway (dependency inversion, checked by ArchUnit).
 */
public interface ApprovedCallExecutor {

    record ExecutionResult(boolean success, String outcome, Object result, String detail) {
    }

    ExecutionResult execute(ApprovalRequest approval, Map<String, Object> finalArguments);
}
