package com.agentgate.agentgate.policy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Pure, in-memory policy evaluation (FR3). Default deny; an explicit DENY
 * beats any ALLOW; an ALLOW applies only when its argument conditions hold.
 * DRY_RUN rules never change the decision; they report which rule
 * <em>would</em> have blocked an allowed call.
 */
public class PolicyEngine {

    public static final String WILDCARD = "*";
    public static final String DEFAULT_DENY = "DEFAULT_DENY";
    public static final String DEFAULT_AMOUNT_FIELD = "amountBdt";

    public enum Effect {
        ALLOW,
        DENY
    }

    public enum Mode {
        ENFORCE,
        DRY_RUN
    }

    public record PolicyRequest(
            String agentId,
            String toolName,
            Map<String, Object> arguments,
            String endUserId) {

        public PolicyRequest {
            Objects.requireNonNull(agentId, "agentId");
            Objects.requireNonNull(toolName, "toolName");
            arguments = arguments == null ? Map.of() : Map.copyOf(arguments);
        }

        public PolicyRequest(String agentId, String toolName, Map<String, Object> arguments) {
            this(agentId, toolName, arguments, null);
        }
    }

    /**
     * One rule. {@code agentId} and {@code toolName} accept "*".
     * {@code maxAmountBdt} limits the numeric argument named
     * {@code amountField} (default "amountBdt"). {@code ownerField} requires
     * that argument to equal the end user the agent acts for.
     * {@code endUser}, when set, limits the rule to that end user.
     */
    public record PolicyRule(
            String id,
            String agentId,
            String toolName,
            Effect effect,
            BigDecimal maxAmountBdt,
            String amountField,
            String ownerField,
            String endUser,
            Mode mode) {

        public PolicyRule {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(agentId, "agentId");
            Objects.requireNonNull(toolName, "toolName");
            Objects.requireNonNull(effect, "effect");
            if (id.isBlank() || agentId.isBlank() || toolName.isBlank()) {
                throw new IllegalArgumentException("Policy identifiers must not be blank");
            }
            if (maxAmountBdt != null && maxAmountBdt.signum() < 0) {
                throw new IllegalArgumentException("Amount limit cannot be negative");
            }
            amountField = blankToNull(amountField);
            ownerField = blankToNull(ownerField);
            endUser = blankToNull(endUser);
            mode = mode == null ? Mode.ENFORCE : mode;
        }

        public PolicyRule(String id, String agentId, String toolName, Effect effect, BigDecimal maxAmountBdt) {
            this(id, agentId, toolName, effect, maxAmountBdt, null, null, null, Mode.ENFORCE);
        }

        boolean matches(PolicyRequest request) {
            return (WILDCARD.equals(agentId) || agentId.equals(request.agentId()))
                    && (WILDCARD.equals(toolName) || toolName.equals(request.toolName()))
                    && (endUser == null || endUser.equals(request.endUserId()));
        }

        private static String blankToNull(String value) {
            return value == null || value.isBlank() ? null : value;
        }
    }

    public record PolicyDecision(
            boolean allowed,
            String ruleId,
            long policyVersion,
            String reason,
            String dryRunRuleId) {

        public PolicyDecision(boolean allowed, String ruleId, long policyVersion, String reason) {
            this(allowed, ruleId, policyVersion, reason, null);
        }

        public PolicyDecision withReason(String newReason) {
            return new PolicyDecision(allowed, ruleId, policyVersion, newReason, dryRunRuleId);
        }
    }

    private record PolicySnapshot(long version, List<PolicyRule> rules) {
    }

    private final AtomicReference<PolicySnapshot> current =
            new AtomicReference<>(new PolicySnapshot(0, List.of()));

    public synchronized void replacePolicies(long version, List<PolicyRule> rules) {
        Objects.requireNonNull(rules, "rules");
        if (version <= current.get().version()) {
            throw new IllegalArgumentException("Policy version must increase");
        }
        current.set(new PolicySnapshot(version, List.copyOf(rules)));
    }

    public long version() {
        return current.get().version();
    }

    public List<PolicyRule> rules() {
        return current.get().rules();
    }

    public PolicyDecision evaluate(PolicyRequest request) {
        Objects.requireNonNull(request, "request");
        PolicySnapshot snapshot = current.get();
        List<PolicyRule> enforced = snapshot.rules().stream()
                .filter(rule -> rule.mode() == Mode.ENFORCE)
                .toList();
        PolicyDecision decision = decide(enforced, enforced, request, snapshot.version());
        if (!decision.allowed()) {
            return decision;
        }
        List<PolicyRule> dryRunAllows = snapshot.rules().stream()
                .filter(rule -> rule.mode() == Mode.DRY_RUN
                        && rule.effect() == Effect.ALLOW
                        && rule.matches(request))
                .toList();
        List<PolicyRule> shadowAllows = dryRunAllows.isEmpty() ? enforced : dryRunAllows;
        PolicyDecision shadow = decide(snapshot.rules(), shadowAllows, request, snapshot.version());
        if (!shadow.allowed()) {
            String blocking = DEFAULT_DENY.equals(shadow.ruleId()) && !dryRunAllows.isEmpty()
                    ? dryRunAllows.get(0).id()
                    : shadow.ruleId();
            return new PolicyDecision(true, decision.ruleId(), decision.policyVersion(),
                    decision.reason() + "; dry-run rule " + blocking
                            + " would block: " + shadow.reason(),
                    blocking);
        }
        return decision;
    }

    /** True when some enforced ALLOW rule names this agent and tool. Used to list tools. */
    public boolean mayEverAllow(String agentId, String toolName) {
        PolicyRequest probe = new PolicyRequest(agentId, toolName, Map.of());
        boolean denied = current.get().rules().stream()
                .anyMatch(rule -> rule.mode() == Mode.ENFORCE
                        && rule.effect() == Effect.DENY
                        && rule.endUser() == null
                        && rule.matches(probe));
        if (denied) {
            return false;
        }
        return current.get().rules().stream()
                .anyMatch(rule -> rule.mode() == Mode.ENFORCE
                        && rule.effect() == Effect.ALLOW
                        && (WILDCARD.equals(rule.agentId()) || rule.agentId().equals(agentId))
                        && (WILDCARD.equals(rule.toolName()) || rule.toolName().equals(toolName)));
    }

    private static PolicyDecision decide(
            List<PolicyRule> denyCandidates,
            List<PolicyRule> allowCandidates,
            PolicyRequest request,
            long version) {
        for (PolicyRule rule : denyCandidates) {
            if (rule.effect() == Effect.DENY && rule.matches(request)) {
                return new PolicyDecision(false, rule.id(), version, "Explicit deny rule");
            }
        }
        String failure = null;
        for (PolicyRule rule : allowCandidates) {
            if (rule.effect() != Effect.ALLOW || !rule.matches(request)) {
                continue;
            }
            String unmet = unmetCondition(rule, request);
            if (unmet == null) {
                return new PolicyDecision(true, rule.id(), version, "Explicit allow rule");
            }
            if (failure == null) {
                failure = "Allow rule " + rule.id() + " matched but " + unmet;
            }
        }
        return new PolicyDecision(false, DEFAULT_DENY, version,
                failure == null ? "No matching allow rule" : failure);
    }

    private static String unmetCondition(PolicyRule rule, PolicyRequest request) {
        if (rule.maxAmountBdt() != null) {
            String field = rule.amountField() == null ? DEFAULT_AMOUNT_FIELD : rule.amountField();
            Object value = request.arguments().get(field);
            if (value == null) {
                return "argument " + field + " is missing";
            }
            if (!(value instanceof Number) && !(value instanceof String)) {
                return "argument " + field + " is not a number";
            }
            try {
                BigDecimal amount = new BigDecimal(value.toString().strip());
                if (amount.signum() < 0) {
                    return "argument " + field + " is negative";
                }
                if (amount.compareTo(rule.maxAmountBdt()) > 0) {
                    return "argument " + field + " exceeds " + rule.maxAmountBdt().toPlainString();
                }
            } catch (NumberFormatException exception) {
                return "argument " + field + " is not a number";
            }
        }
        if (rule.ownerField() != null) {
            if (request.endUserId() == null) {
                return "no end user was given for an owner-restricted rule";
            }
            Object owner = request.arguments().get(rule.ownerField());
            if (owner == null || !request.endUserId().equals(owner.toString())) {
                return "argument " + rule.ownerField() + " is not the requesting end user";
            }
        }
        return null;
    }
}
