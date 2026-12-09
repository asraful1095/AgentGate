package com.agentgate.agentgate.registry;

/** Published after any registry change so caches refresh at once. */
public record ToolRegistryChangedEvent(String toolName) {
}
