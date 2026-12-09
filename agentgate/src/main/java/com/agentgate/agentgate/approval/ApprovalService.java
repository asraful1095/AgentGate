package com.agentgate.agentgate.approval;

import com.agentgate.agentgate.audit.AuditEvent;
import com.agentgate.agentgate.common.AgentGateProperties;
import com.agentgate.agentgate.common.ConflictException;
import com.agentgate.agentgate.common.Json;
import com.agentgate.agentgate.common.NotFoundException;
import com.agentgate.agentgate.common.Redactor;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Human approval lifecycle for high-risk calls (FR4). Transitions are
 * compare-and-set on the stored state, so concurrent approvers, the expiry
 * sweep and the kill switch cannot overwrite each other.
 */
@Service
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);
    private static final String SYSTEM = "system";

    private final ApprovalRepository repository;
    private final ApplicationEventPublisher events;
    private final ObjectProvider<ApprovedCallExecutor> executor;
    private final TransactionTemplate tx;
    private final TaskScheduler scheduler;
    private final AgentGateProperties properties;
    private final MeterRegistry meters;

    public ApprovalService(
            ApprovalRepository repository,
            ApplicationEventPublisher events,
            ObjectProvider<ApprovedCallExecutor> executor,
            PlatformTransactionManager transactions,
            TaskScheduler scheduler,
            AgentGateProperties properties,
            MeterRegistry meters) {
        this.repository = repository;
        this.events = events;
        this.executor = executor;
        this.tx = new TransactionTemplate(transactions);
        this.scheduler = scheduler;
        this.properties = properties;
        this.meters = meters;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startExpirySweep() {
        scheduler.scheduleWithFixedDelay(this::expireOverdue,
                properties.approval().expiryCheckInterval());
    }

    public ApprovalRequest create(ApprovalDraft draft) {
        Instant now = Instant.now();
        ApprovalRequest request = new ApprovalRequest(
                UUID.randomUUID(), draft.callId(), draft.agentId(), draft.endUserId(),
                draft.toolName(), draft.ruleId(), draft.policyVersion(), ApprovalState.PENDING,
                draft.arguments(), null, now, now.plus(properties.approval().timeout()),
                null, null, null, null);
        tx.executeWithoutResult(status -> {
            repository.insert(request);
            events.publishEvent(new ApprovalRequestedEvent(request, draft.riskLevel()));
        });
        meters.counter("agentgate.approvals", "event", "requested").increment();
        return request;
    }

    public ApprovalRequest get(UUID id) {
        return repository.find(id)
                .orElseThrow(() -> new NotFoundException("Approval not found: " + id));
    }

    /** What the calling agent may see about its own held call. */
    public ApprovalRequest getForAgent(UUID id, String agentId) {
        ApprovalRequest request = get(id);
        if (!request.agentId().equals(agentId)) {
            throw new NotFoundException("Approval not found: " + id);
        }
        return request;
    }

    public List<ApprovalRequest> page(ApprovalState state, String agentId, String toolName,
                                      int page, int size) {
        return repository.page(state, agentId, toolName, page, size);
    }

    public long count(ApprovalState state, String agentId, String toolName) {
        return repository.count(state, agentId, toolName);
    }

    /**
     * Approves (optionally with edited arguments) and then executes the call.
     * The agent sees the outcome when it polls the approval.
     */
    public ApprovalRequest approve(UUID id, String reviewer, Map<String, Object> editedArguments, String note) {
        ApprovalRequest current = get(id);
        if (current.state() != ApprovalState.PENDING) {
            throw new ConflictException("Approval is " + current.state() + ", not PENDING");
        }
        if (current.expiresAt().isBefore(Instant.now())) {
            expire(current);
            throw new ConflictException("Approval expired before it was decided");
        }
        Boolean changed = tx.execute(status -> {
            boolean ok = repository.transition(id, ApprovalState.PENDING, ApprovalState.APPROVED,
                    reviewer, note, editedArguments, null);
            if (ok) {
                audit(current, editedArguments == null ? "APPROVED" : "APPROVED_WITH_EDITS",
                        reviewer, note, editedArguments);
            }
            return ok;
        });
        if (!Boolean.TRUE.equals(changed)) {
            throw new ConflictException("Approval was decided concurrently");
        }
        meters.counter("agentgate.approvals", "event", "approved").increment();
        ApprovalRequest approved = get(id);
        ApprovedCallExecutor.ExecutionResult result;
        try {
            result = executor.getObject().execute(approved, approved.finalArguments());
        } catch (RuntimeException exception) {
            log.error("Approved call {} failed", id, exception);
            result = new ApprovedCallExecutor.ExecutionResult(false, "TOOL_ERROR", null,
                    "Execution failed: " + exception.getMessage());
        }
        ApprovalState finalState = result.success() ? ApprovalState.EXECUTED : ApprovalState.FAILED;
        Map<String, Object> stored = new java.util.LinkedHashMap<>();
        stored.put("outcome", result.outcome());
        stored.put("detail", result.detail());
        stored.put("result", result.result());
        repository.transition(id, ApprovalState.APPROVED, finalState, null, null, null, stored);
        return get(id);
    }

    public ApprovalRequest reject(UUID id, String reviewer, String note) {
        ApprovalRequest current = get(id);
        boolean changed = Boolean.TRUE.equals(tx.execute(status -> {
            boolean ok = repository.transition(id, ApprovalState.PENDING, ApprovalState.REJECTED,
                    reviewer, note == null ? "Rejected by approver" : note, null, null);
            if (ok) {
                audit(current, "REJECTED", reviewer, note, null);
            }
            return ok;
        }));
        if (!changed) {
            throw new ConflictException("Approval is no longer PENDING");
        }
        meters.counter("agentgate.approvals", "event", "rejected").increment();
        return get(id);
    }

    /** Timeout sweep: unanswered requests are rejected as EXPIRED. */
    public void expireOverdue() {
        try {
            for (UUID id : repository.overdue(Instant.now())) {
                repository.find(id).ifPresent(this::expire);
            }
        } catch (RuntimeException exception) {
            log.warn("Approval expiry sweep failed: {}", exception.getMessage());
        }
    }

    private void expire(ApprovalRequest request) {
        tx.executeWithoutResult(status -> {
            if (repository.transition(request.id(), ApprovalState.PENDING, ApprovalState.EXPIRED,
                    SYSTEM, "No decision within " + properties.approval().timeout(), null, null)) {
                audit(request, "EXPIRED", SYSTEM, "approval timeout", null);
                meters.counter("agentgate.approvals", "event", "expired").increment();
            }
        });
    }

    public int cancelForAgent(String agentId, String reason, String by) {
        return cancel(repository.openForAgent(agentId), reason, by);
    }

    public int cancelForTools(Collection<String> toolNames, String reason, String by) {
        return cancel(repository.openForTools(toolNames), reason, by);
    }

    public int cancelAll(String reason, String by) {
        return cancel(repository.openAll(), reason, by);
    }

    private int cancel(List<ApprovalRequest> open, String reason, String by) {
        int cancelled = 0;
        for (ApprovalRequest request : open) {
            Boolean ok = tx.execute(status -> {
                boolean changed = repository.transition(request.id(), request.state(),
                        ApprovalState.CANCELLED, by, reason, null, null);
                if (changed) {
                    audit(request, "CANCELLED", by, reason, null);
                }
                return changed;
            });
            if (Boolean.TRUE.equals(ok)) {
                cancelled++;
            }
        }
        if (cancelled > 0) {
            meters.counter("agentgate.approvals", "event", "cancelled").increment(cancelled);
        }
        return cancelled;
    }

    private void audit(ApprovalRequest request, String decision, String approver, String note,
                       Map<String, Object> editedArguments) {
        Object args = editedArguments != null ? editedArguments : request.arguments();
        events.publishEvent(new AuditEvent(
                request.callId(), request.agentId(), request.endUserId(), request.toolName(),
                null, Json.write(Redactor.redactAll(args)), decision, request.ruleId(),
                request.policyVersion(), request.id(), approver, null, note,
                AuditEvent.currentTraceId(), null));
    }
}
