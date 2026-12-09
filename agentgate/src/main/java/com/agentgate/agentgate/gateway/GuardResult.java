package com.agentgate.agentgate.gateway;

/** What a guard decided: continue, stop with an outcome, or hold for a human. */
public sealed interface GuardResult {

    record Proceed() implements GuardResult {
    }

    record Block(Outcome outcome, String reason, String ruleId) implements GuardResult {
    }

    record Hold(String reason) implements GuardResult {
    }

    Proceed PROCEED = new Proceed();

    static GuardResult proceed() {
        return PROCEED;
    }

    static GuardResult block(Outcome outcome, String reason) {
        return new Block(outcome, reason, null);
    }

    static GuardResult block(Outcome outcome, String reason, String ruleId) {
        return new Block(outcome, reason, ruleId);
    }

    static GuardResult hold(String reason) {
        return new Hold(reason);
    }
}
