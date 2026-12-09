package com.agentgate.agentgate.approval;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApprovalStateTest {

    @Test
    void pendingCanBeDecidedExpiredOrCancelled() {
        assertEquals(ApprovalState.APPROVED, ApprovalState.PENDING.transitionTo(ApprovalState.APPROVED));
        assertTrue(ApprovalState.PENDING.canTransitionTo(ApprovalState.REJECTED));
        assertTrue(ApprovalState.PENDING.canTransitionTo(ApprovalState.EXPIRED));
        assertTrue(ApprovalState.PENDING.canTransitionTo(ApprovalState.CANCELLED));
        assertFalse(ApprovalState.PENDING.canTransitionTo(ApprovalState.EXECUTED));
    }

    @Test
    void terminalStatesCannotMove() {
        for (ApprovalState state : new ApprovalState[]{ApprovalState.REJECTED, ApprovalState.EXPIRED,
                ApprovalState.CANCELLED, ApprovalState.EXECUTED, ApprovalState.FAILED}) {
            assertTrue(state.isTerminal());
            assertThrows(IllegalStateException.class, () -> state.transitionTo(ApprovalState.APPROVED));
        }
    }

    @Test
    void approvedEndsInExecutedFailedOrCancelled() {
        assertTrue(ApprovalState.APPROVED.canTransitionTo(ApprovalState.EXECUTED));
        assertTrue(ApprovalState.APPROVED.canTransitionTo(ApprovalState.FAILED));
        assertTrue(ApprovalState.APPROVED.canTransitionTo(ApprovalState.CANCELLED));
        assertFalse(ApprovalState.APPROVED.canTransitionTo(ApprovalState.REJECTED));
    }
}
