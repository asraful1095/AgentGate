package com.agentgate.agentgate.killswitch;

public enum KillSwitchScope {
    /** Every tool call through the gateway. */
    GLOBAL,
    /** Every call by one agent. */
    AGENT,
    /** Every call to one tool. */
    TOOL,
    /** Every call to a tool marked as a write operation. */
    ALL_WRITES
}
