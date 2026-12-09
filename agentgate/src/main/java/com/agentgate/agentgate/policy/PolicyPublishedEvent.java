package com.agentgate.agentgate.policy;

/** Published after a new policy version commits; the cache reloads at once. */
public record PolicyPublishedEvent(long version) {
}
