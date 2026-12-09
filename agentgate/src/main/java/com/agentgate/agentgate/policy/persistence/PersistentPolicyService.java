package com.agentgate.agentgate.policy.persistence;

import com.agentgate.agentgate.common.ConflictException;
import com.agentgate.agentgate.policy.PolicyEngine.Effect;
import com.agentgate.agentgate.policy.PolicyEngine.Mode;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyRule;
import com.agentgate.agentgate.policy.PolicyPublishedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Versioned policy store (FR3). Every publish creates a new immutable
 * version; optimistic concurrency via {@code expectedVersion}.
 */
@Service
public class PersistentPolicyService {

    public record PolicyVersionView(long version, java.time.Instant createdAt,
                                    String createdBy, String comment) {
    }

    private final PolicyVersionRepository versions;
    private final PolicyRuleRepository rules;
    private final ApplicationEventPublisher events;

    public PersistentPolicyService(
            PolicyVersionRepository versions,
            PolicyRuleRepository rules,
            ApplicationEventPublisher events) {
        this.versions = versions;
        this.rules = rules;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public long currentVersion() {
        return versions.findTopByOrderByVersionDesc()
                .map(PolicyVersionEntity::getVersion)
                .orElse(0L);
    }

    @Transactional
    public long publish(long expectedVersion, List<PolicyRule> newRules) {
        return publish(expectedVersion, newRules, null, null);
    }

    @Transactional
    public long publish(long expectedVersion, List<PolicyRule> newRules, String author, String comment) {
        Objects.requireNonNull(newRules, "rules");
        long current = currentVersion();
        if (expectedVersion != current) {
            throw new ConflictException("Policy version conflict. Current version: " + current);
        }
        validate(newRules);
        long next = current + 1;
        versions.saveAndFlush(new PolicyVersionEntity(next, author,
                comment == null ? null : comment.substring(0, Math.min(500, comment.length()))));
        for (PolicyRule rule : newRules) {
            rules.save(new PolicyRuleEntity(
                    next, rule.id(), rule.agentId(), rule.toolName(), rule.effect().name(),
                    rule.maxAmountBdt(), rule.mode().name(), rule.amountField(),
                    rule.ownerField(), rule.endUser()));
        }
        rules.flush();
        events.publishEvent(new PolicyPublishedEvent(next));
        return next;
    }

    /** Re-publishes the rules of an older version as a new version. */
    @Transactional
    public long rollback(long targetVersion, String author) {
        List<PolicyRule> old = rulesOf(targetVersion);
        if (old.isEmpty() && targetVersion != 0 && versions.findById(targetVersion).isEmpty()) {
            throw new IllegalArgumentException("Unknown policy version " + targetVersion);
        }
        return publish(currentVersion(), old, author, "Rollback to version " + targetVersion);
    }

    @Transactional(readOnly = true)
    public List<PolicyRule> activeRules() {
        return rulesOf(currentVersion());
    }

    @Transactional(readOnly = true)
    public List<PolicyRule> rulesOf(long version) {
        if (version == 0) {
            return List.of();
        }
        return rules.findByPolicyVersionOrderByIdAsc(version)
                .stream()
                .map(entity -> new PolicyRule(
                        entity.getRuleId(),
                        entity.getAgentId(),
                        entity.getToolName(),
                        Effect.valueOf(entity.getEffect()),
                        entity.getMaxAmountBdt(),
                        entity.getAmountField(),
                        entity.getOwnerField(),
                        entity.getEndUser(),
                        Mode.valueOf(entity.getMode())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<PolicyVersionView> versionHistory(int page, int size) {
        return versions.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "version")))
                .map(v -> new PolicyVersionView(v.getVersion(), v.getCreatedAt(),
                        v.getCreatedBy(), v.getComment()));
    }

    public static void validate(List<PolicyRule> newRules) {
        Set<String> ruleIds = new HashSet<>();
        for (PolicyRule rule : newRules) {
            Objects.requireNonNull(rule, "policy rule");
            if (!ruleIds.add(rule.id())) {
                throw new IllegalArgumentException("Duplicate rule ID: " + rule.id());
            }
            if (rule.id().length() > 120 || rule.agentId().length() > 120
                    || rule.toolName().length() > 120
                    || (rule.endUser() != null && rule.endUser().length() > 120)
                    || (rule.amountField() != null && rule.amountField().length() > 64)
                    || (rule.ownerField() != null && rule.ownerField().length() > 64)) {
                throw new IllegalArgumentException("Policy identifier too long");
            }
            if (rule.maxAmountBdt() != null
                    && (rule.maxAmountBdt().scale() > 2 || rule.maxAmountBdt().precision() > 20)) {
                throw new IllegalArgumentException("Invalid monetary precision");
            }
        }
    }
}
