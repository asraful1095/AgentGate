package com.agentgate.agentgate.limits;

/** Published when a call is blocked by a rate limit, quota or blast-radius cap. */
public record LimitBreachedEvent(String kind, String agentId, String toolName, String message) {
}
