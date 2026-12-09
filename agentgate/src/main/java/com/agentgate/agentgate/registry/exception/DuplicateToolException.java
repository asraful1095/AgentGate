
package com.agentgate.agentgate.registry.exception;

public class DuplicateToolException extends RuntimeException {

    public DuplicateToolException(String toolName) {
        super("Tool name already registered: " + toolName);
    }
}
