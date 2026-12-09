package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.agents.AgentDirectory;
import com.agentgate.agentgate.approval.ApprovalDraft;
import com.agentgate.agentgate.approval.ApprovalRequest;
import com.agentgate.agentgate.approval.ApprovalService;
import com.agentgate.agentgate.approval.ApprovedCallExecutor;
import com.agentgate.agentgate.audit.AuditEvent;
import com.agentgate.agentgate.common.CallContext;
import com.agentgate.agentgate.common.Json;
import com.agentgate.agentgate.common.Redactor;
import com.agentgate.agentgate.gateway.invoke.DownstreamFailureException;
import com.agentgate.agentgate.gateway.invoke.ToolInvocationService;
import com.agentgate.agentgate.gateway.invoke.ToolResult;
import com.agentgate.agentgate.gateway.invoke.ToolUnavailableException;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyDecision;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Facade over the whole governance pipeline: guards (Chain of
 * Responsibility), approval hold, downstream invocation (Strategy +
 * Decorator), result filters, audit event (Observer) and metrics.
 */
@Service
public class GatewayService implements ApprovedCallExecutor {

    private static final Logger log = LoggerFactory.getLogger(GatewayService.class);

    private final List<CallGuard> guards;
    private final List<ResultFilter> filters;
    private final ToolInvocationService invoker;
    private final ApprovalService approvals;
    private final AgentDirectory agents;
    private final ApplicationEventPublisher events;
    private final MeterRegistry meters;
    private final Timer overhead;

    public GatewayService(List<CallGuard> guards, List<ResultFilter> filters,
                          ToolInvocationService invoker, ApprovalService approvals,
                          AgentDirectory agents, ApplicationEventPublisher events,
                          MeterRegistry meters) {
        this.guards = List.copyOf(guards);
        this.filters = List.copyOf(filters);
        this.invoker = invoker;
        this.approvals = approvals;
        this.agents = agents;
        this.events = events;
        this.meters = meters;
        this.overhead = Timer.builder("agentgate.gateway.overhead")
                .description("Time added by the gateway, excluding the downstream tool")
                .publishPercentiles(0.5, 0.95, 0.99)
                .publishPercentileHistogram()
                .register(meters);
    }

    /** Builds the caller context for an authenticated agent. */
    public CallContext contextFor(String agentId, String endUserId) {
        return new CallContext(agentId, endUserId, agents.clearanceOf(agentId));
    }

    public CallOutcome handle(ToolCall call) {
        long start = System.nanoTime();
        GuardContext context = new GuardContext(call, call.arguments(), false);
        for (CallGuard guard : guards) {
            GuardResult result = guard.check(context);
            if (result instanceof GuardResult.Block block) {
                return finish(context, start, 0, block.outcome(), block.reason(),
                        block.ruleId() != null ? block.ruleId() : ruleOf(context), null, null, null);
            }
            if (result instanceof GuardResult.Hold hold) {
                return hold(context, start, hold.reason());
            }
        }
        return execute(context, start, null, null);
    }

    /** Runs an approved call (FR4) through the guards that still apply. */
    @Override
    public ExecutionResult execute(ApprovalRequest approval, Map<String, Object> finalArguments) {
        long start = System.nanoTime();
        ToolCall call = new ToolCall(approval.callId() == null ? UUID.randomUUID() : approval.callId(),
                contextFor(approval.agentId(), approval.endUserId()),
                approval.toolName(), finalArguments);
        GuardContext context = new GuardContext(call, finalArguments, true);
        for (CallGuard guard : guards) {
            if (!guard.appliesOnResume()) {
                continue;
            }
            GuardResult result = guard.check(context);
            if (result instanceof GuardResult.Block block) {
                CallOutcome outcome = finish(context, start, 0, block.outcome(), block.reason(),
                        block.ruleId() != null ? block.ruleId() : ruleOf(context),
                        approval.id(), approval.decidedBy(), null);
                return new ExecutionResult(false, outcome.outcome().name(), null, outcome.reason());
            }
        }
        CallOutcome outcome = execute(context, start, approval.id(), approval.decidedBy());
        return new ExecutionResult(outcome.outcome() == Outcome.EXECUTED, outcome.outcome().name(),
                outcome.result(), outcome.reason());
    }

    private CallOutcome hold(GuardContext context, long start, String reason) {
        PolicyDecision policy = context.policy();
        ApprovalRequest approval = approvals.create(new ApprovalDraft(
                context.call().callId(), context.agentId(), context.endUserId(),
                context.tool().name(), context.tool().riskLevel().name(),
                policy == null ? null : policy.ruleId(),
                policy == null ? 0 : policy.policyVersion(),
                context.arguments()));
        return finish(context, start, 0, Outcome.PENDING_APPROVAL,
                reason + "; poll GET /api/gateway/calls/" + approval.id()
                        + " (expires " + approval.expiresAt() + ")",
                ruleOf(context), approval.id(), null, null);
    }

    private CallOutcome execute(GuardContext context, long start, UUID approvalId, String approver) {
        long downstreamStart = System.nanoTime();
        try {
            ToolResult result = invoker.invoke(context.tool(), context.arguments(),
                    context.call().context(), context.call().callId());
            long downstream = System.nanoTime() - downstreamStart;
            for (ResultFilter filter : filters) {
                result = filter.apply(result, context);
            }
            return finish(context, start, downstream, Outcome.EXECUTED,
                    "Tool answered with status " + result.status(), ruleOf(context),
                    approvalId, approver, result);
        } catch (ToolUnavailableException exception) {
            return finish(context, start, System.nanoTime() - downstreamStart,
                    Outcome.TOOL_UNAVAILABLE, exception.getMessage(), ruleOf(context),
                    approvalId, approver, null);
        } catch (DownstreamFailureException exception) {
            return finish(context, start, System.nanoTime() - downstreamStart,
                    exception.isTimeout() ? Outcome.TOOL_TIMEOUT : Outcome.TOOL_ERROR,
                    exception.getMessage(), ruleOf(context), approvalId, approver, null);
        } catch (IllegalArgumentException exception) {
            return finish(context, start, System.nanoTime() - downstreamStart,
                    Outcome.INVALID_ARGUMENTS, exception.getMessage(), ruleOf(context),
                    approvalId, approver, null);
        }
    }

    private CallOutcome finish(GuardContext context, long start, long downstreamNanos,
                               Outcome outcome, String reason, String ruleId,
                               UUID approvalId, String approver, ToolResult result) {
        long totalNanos = System.nanoTime() - start;
        overhead.record(Math.max(0, totalNanos - downstreamNanos), TimeUnit.NANOSECONDS);
        meters.counter("agentgate.calls", "outcome", outcome.name()).increment();
        long latencyMs = TimeUnit.NANOSECONDS.toMillis(totalNanos);
        PolicyDecision policy = context.policy();
        Long version = policy == null ? null : policy.policyVersion();
        String dryRun = policy == null ? null : policy.dryRunRuleId();
        ToolCall call = context.call();
        String risk = context.tool() == null ? null : context.tool().riskLevel().name();
        String args = safeArgs(context.arguments());

        events.publishEvent(new AuditEvent(call.callId(), call.context().agentId(),
                call.context().endUserId(), call.toolName(), risk, args, outcome.name(), ruleId,
                version, approvalId, approver, latencyMs,
                reason + (result != null && result.truncated() ? " (result truncated)" : ""),
                AuditEvent.currentTraceId(), null));
        if (dryRun != null) {
            log.info("DRY RUN: rule {} would have blocked call {} ({} -> {})",
                    dryRun, call.callId(), call.context().agentId(), call.toolName());
            meters.counter("agentgate.policy.dryrun.would_block").increment();
            events.publishEvent(new AuditEvent(call.callId(), call.context().agentId(),
                    call.context().endUserId(), call.toolName(), risk, args,
                    "DRY_RUN_WOULD_BLOCK", dryRun, version, approvalId, approver, null,
                    policy.reason(), AuditEvent.currentTraceId(), null));
        }
        return new CallOutcome(call.callId(), outcome, reason, ruleId, version, approvalId,
                result == null ? null : result.status(),
                result == null ? null : result.body(),
                result == null ? List.of() : result.notices(),
                dryRun, latencyMs);
    }

    private static String ruleOf(GuardContext context) {
        return context.policy() == null ? null : context.policy().ruleId();
    }

    private static String safeArgs(Map<String, Object> arguments) {
        try {
            String json = Json.write(Redactor.redactAll(arguments));
            return json.length() > 8000 ? json.substring(0, 8000) + "...(truncated)" : json;
        } catch (RuntimeException exception) {
            return "\"<unserialisable arguments>\"";
        }
    }
}
