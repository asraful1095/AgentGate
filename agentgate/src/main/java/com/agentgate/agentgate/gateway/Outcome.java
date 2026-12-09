package com.agentgate.agentgate.gateway;

/** Every possible end of a governed call, with the HTTP status the agent gets. */
public enum Outcome {
    EXECUTED(200),
    PENDING_APPROVAL(202),
    INVALID_ARGUMENTS(400),
    DENIED_BY_POLICY(403),
    UNKNOWN_TOOL(404),
    KILLED(423),
    RATE_LIMITED(429),
    QUOTA_EXCEEDED(429),
    BLAST_RADIUS_EXCEEDED(429),
    TOOL_ERROR(502),
    TOOL_UNAVAILABLE(503),
    TOOL_TIMEOUT(504);

    private final int httpStatus;

    Outcome(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }
}
