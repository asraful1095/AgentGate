package com.agentgate.agentgate.gateway;

/**
 * Chain of Responsibility link (FR3, FR5, FR6, FR8, FR10). Guards are Spring
 * beans ordered with {@code @Order}; the first that does not proceed ends
 * the chain. A new guard is a new bean - the pipeline is not edited.
 */
public interface CallGuard {

    GuardResult check(GuardContext context);

    /** Whether the guard runs again when an approved call is executed. */
    default boolean appliesOnResume() {
        return true;
    }
}
