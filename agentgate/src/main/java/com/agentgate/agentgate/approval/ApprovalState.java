package com.agentgate.agentgate.approval;

import java.util.Set;

/**
 * State pattern for the approval lifecycle (FR4). Each state knows which
 * states may follow it; an illegal transition is a programming error.
 *
 * <pre>
 * PENDING --approve--> APPROVED --execute ok--> EXECUTED
 *    |                    |------execute fails--> FAILED
 *    |--reject---> REJECTED
 *    |--timeout--> EXPIRED
 *    |--kill-----> CANCELLED <--kill-- APPROVED
 * </pre>
 */
public enum ApprovalState {
    PENDING,
    APPROVED,
    REJECTED,
    EXPIRED,
    CANCELLED,
    EXECUTED,
    FAILED;

    public Set<ApprovalState> next() {
        return switch (this) {
            case PENDING -> Set.of(APPROVED, REJECTED, EXPIRED, CANCELLED);
            case APPROVED -> Set.of(EXECUTED, FAILED, CANCELLED);
            default -> Set.of();
        };
    }

    public boolean canTransitionTo(ApprovalState target) {
        return next().contains(target);
    }

    public ApprovalState transitionTo(ApprovalState target) {
        if (!canTransitionTo(target)) {
            throw new IllegalStateException(
                    "Approval cannot move from " + this + " to " + target);
        }
        return target;
    }

    public boolean isTerminal() {
        return next().isEmpty();
    }
}
