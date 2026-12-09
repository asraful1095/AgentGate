package com.agentgate.agentgate.policy;

import com.agentgate.agentgate.common.AgentGateProperties;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyDecision;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyRequest;
import com.agentgate.agentgate.policy.persistence.PersistentPolicyService;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Serves policy decisions from memory (QA2) and reloads the store every
 * {@code agentgate.policy.refresh-interval} (default 5 s, so a publish takes
 * effect within 10 s even on another instance) and immediately after a local
 * publish (FR3).
 *
 * <p>Fail-safe (QA4): when the store is unreachable, medium- and high-risk
 * calls fail closed; low-risk calls keep using the last known policy for
 * {@code agentgate.policy.failsafe-window} (default 5 min).
 */
@Component
public class PolicyCache {

    public static final String FAIL_CLOSED_RULE = "FAIL_CLOSED_POLICY_STORE";

    private static final Logger log = LoggerFactory.getLogger(PolicyCache.class);

    private final PersistentPolicyService store;
    private final TaskScheduler scheduler;
    private final AgentGateProperties properties;
    private final Clock clock;
    private final AtomicReference<PolicyEngine> engine = new AtomicReference<>(new PolicyEngine());
    private final ScheduledExecutorService refresher = Executors.newSingleThreadScheduledExecutor(
            task -> Thread.ofPlatform().name("agentgate-policy-refresh").daemon(true).unstarted(task));
    private volatile Instant lastSuccess = Instant.EPOCH;
    private volatile boolean storeReachable;

    public PolicyCache(
            PersistentPolicyService store,
            TaskScheduler scheduler,
            AgentGateProperties properties,
            MeterRegistry meters) {
        this.store = store;
        this.scheduler = scheduler;
        this.properties = properties;
        this.clock = Clock.systemUTC();
        Gauge.builder("agentgate.policy.version", this, cache -> cache.version())
                .description("Policy version currently enforced")
                .register(meters);
        Gauge.builder("agentgate.policy.store.reachable", this, cache -> cache.storeReachable ? 1 : 0)
                .register(meters);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        refresh();
        long every = properties.policy().refreshInterval().toMillis();
        refresher.scheduleWithFixedDelay(this::refresh, every, every, TimeUnit.MILLISECONDS);
    }

    @jakarta.annotation.PreDestroy
    public void stop() {
        refresher.shutdownNow();
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onPublished(PolicyPublishedEvent event) {
        refresh();
    }

    /** Reloads only when the stored version changed. */
    public synchronized void refresh() {
        try {
            long stored = store.currentVersion();
            if (stored != engine.get().version()) {
                PolicyEngine next = new PolicyEngine();
                if (stored > 0) {
                    next.replacePolicies(stored, store.rulesOf(stored));
                }
                engine.set(next);
                log.info("Policy version {} is now enforced", stored);
            }
            lastSuccess = clock.instant();
            storeReachable = true;
        } catch (RuntimeException exception) {
            if (storeReachable) {
                log.error("Policy store unreachable; failing closed for medium/high risk: {}",
                        exception.getMessage());
            }
            storeReachable = false;
        }
    }

    public PolicyDecision evaluate(PolicyRequest request, boolean lowRisk) {
        PolicyEngine current = engine.get();
        Duration age = Duration.between(lastSuccess, clock.instant());
        boolean fresh = age.compareTo(properties.policy().refreshInterval().multipliedBy(3)) <= 0;
        if (storeReachable && fresh) {
            return current.evaluate(request);
        }
        if (lowRisk && lastSuccess != Instant.EPOCH
                && age.compareTo(properties.policy().failsafeWindow()) <= 0) {
            PolicyDecision decision = current.evaluate(request);
            return decision.withReason(decision.reason()
                    + " (policy store unreachable; last known policy, age "
                    + age.toSeconds() + "s)");
        }
        return new PolicyDecision(false, FAIL_CLOSED_RULE, current.version(),
                lowRisk
                        ? "Policy store unreachable for longer than the fail-safe window"
                        : "Policy store unreachable; medium/high-risk tools fail closed");
    }

    public boolean mayEverAllow(String agentId, String toolName) {
        return engine.get().mayEverAllow(agentId, toolName);
    }

    public long version() {
        return engine.get().version();
    }

    public boolean isStoreReachable() {
        return storeReachable;
    }
}
