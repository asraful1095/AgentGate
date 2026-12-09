package com.agentgate.agentgate.common;

/** Mapped to 409 Problem Details. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
