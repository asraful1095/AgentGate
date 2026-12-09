package com.agentgate.agentgate.common;

/** Mapped to 404 Problem Details. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
