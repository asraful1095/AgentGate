package com.agentgate.agentgate.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.Set;

/**
 * Typed, validated configuration for every AgentGate behaviour (C2).
 * Every value can be overridden with an environment variable, for example
 * AGENTGATE_LIMITS_WRITECALLSPERHOUR=20.
 */
@Validated
@ConfigurationProperties(prefix = "agentgate")
public record AgentGateProperties(
        @Valid @NotNull @DefaultValue Policy policy,
        @Valid @NotNull @DefaultValue Approval approval,
        @Valid @NotNull @DefaultValue Limits limits,
        @Valid @NotNull @DefaultValue Guards guards,
        @Valid @NotNull @DefaultValue Registry registry,
        @Valid @NotNull @DefaultValue Health health,
        @Valid @NotNull @DefaultValue Audit audit,
        @Valid @NotNull @DefaultValue Alerts alerts) {

    /** FR3 / QA4: policy refresh cadence and the low-risk fail-safe window. */
    public record Policy(
            @NotNull @DefaultValue("5s") Duration refreshInterval,
            @NotNull @DefaultValue("5m") Duration failsafeWindow) {
    }

    /** FR4: approval timeout, expiry sweep and notification targets. */
    public record Approval(
            @NotNull @DefaultValue("15m") Duration timeout,
            @NotNull @DefaultValue("5s") Duration expiryCheckInterval,
            String webhookUrl,
            @DefaultValue("http://localhost:8080/approvals.html") String consoleUrl) {
    }

    /** FR6: rate limits, daily quotas and the blast-radius cap. */
    public record Limits(
            @Positive @DefaultValue("12000") int agentRatePerMinute,
            @Positive @DefaultValue("30000") int toolRatePerMinute,
            @Positive @DefaultValue("200000") int agentDailyQuota,
            @Positive @DefaultValue("1000000") int toolDailyQuota,
            @Positive @DefaultValue("100000") int agentToolDailyQuota,
            @Positive @DefaultValue("20") int writeCallsPerHour) {
    }

    /** FR5: guard settings. */
    public record Guards(
            @Min(256) @Max(10_485_760) @DefaultValue("16384") int maxResultBytes,
            @DefaultValue("true") boolean rejectUnknownArguments) {
    }

    /** FR1: registry settings. Internal hosts are allowed only when listed. */
    public record Registry(
            @NotNull @DefaultValue Set<String> allowedInternalHosts,
            @NotNull @DefaultValue("5s") Duration refreshInterval) {
    }

    /** FR10: circuit-breaker settings shared by every tool. */
    public record Health(
            @DecimalMin("1") @DecimalMax("100") @DefaultValue("50") float failureRateThreshold,
            @Min(2) @DefaultValue("10") int slidingWindowSize,
            @Min(1) @DefaultValue("5") int minimumCalls,
            @NotNull @DefaultValue("30s") Duration openStateWait) {
    }

    /** FR7: audit writer mode. Async keeps the hot path fast (QA2). */
    public record Audit(
            @DefaultValue("true") boolean async) {
    }

    /** FR6: where limit-breach alerts are posted. */
    public record Alerts(String webhookUrl) {
    }
}
