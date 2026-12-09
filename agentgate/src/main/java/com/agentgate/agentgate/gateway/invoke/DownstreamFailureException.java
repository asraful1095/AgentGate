package com.agentgate.agentgate.gateway.invoke;

/**
 * The tool could not produce an answer: connection error, timeout or 5xx.
 * Counted as a failure by the tool's circuit breaker.
 */
public class DownstreamFailureException extends RuntimeException {

    private final boolean timeout;

    public DownstreamFailureException(String message, boolean timeout, Throwable cause) {
        super(message, cause);
        this.timeout = timeout;
    }

    public boolean isTimeout() {
        return timeout;
    }
}
