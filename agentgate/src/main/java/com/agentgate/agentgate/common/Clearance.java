package com.agentgate.agentgate.common;

/**
 * How much sensitive data an agent may see in tool results (FR5).
 * PUBLIC: e-mail, phone and national ID are redacted.
 * INTERNAL: national ID is redacted.
 * CONFIDENTIAL: nothing is redacted.
 */
public enum Clearance {
    PUBLIC,
    INTERNAL,
    CONFIDENTIAL
}
