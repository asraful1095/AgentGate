package com.agentgate.agentgate.policy.api;

import com.agentgate.agentgate.common.PageResponse;
import com.agentgate.agentgate.common.Paging;
import com.agentgate.agentgate.policy.PolicyCache;
import com.agentgate.agentgate.policy.PolicyEngine;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyDecision;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyRequest;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyRule;
import com.agentgate.agentgate.policy.persistence.PersistentPolicyService;
import com.agentgate.agentgate.policy.persistence.PersistentPolicyService.PolicyVersionView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/policies")
@Tag(name = "Policies", description = "FR3 versioned policies, FR9 playground")
@PreAuthorize("hasAuthority('SCOPE_agentgate.registry.admin')")
public class PolicyController {

    public record PublishRequest(
            @PositiveOrZero long expectedVersion,
            @NotNull @Size(max = 5000) List<PolicyRule> rules,
            @Size(max = 500) String comment) {
    }

    public record RollbackRequest(@PositiveOrZero long targetVersion) {
    }

    public record PlaygroundRequest(
            @NotBlank @Size(max = 120) String agentId,
            @Size(max = 120) String endUserId,
            @NotBlank @Size(max = 120) String toolName,
            Map<String, Object> arguments,
            @Size(max = 5000) List<PolicyRule> draftRules) {
    }

    public record PlaygroundResponse(
            String source,
            PolicyDecision decision,
            PolicyRule decidingRule,
            PolicyRule dryRunRule,
            boolean simulationOnly) {
    }

    public record CurrentPolicy(long version, List<PolicyRule> rules, boolean storeReachable) {
    }

    private final PersistentPolicyService service;
    private final PolicyCache cache;

    public PolicyController(PersistentPolicyService service, PolicyCache cache) {
        this.service = service;
        this.cache = cache;
    }

    @GetMapping
    @Operation(summary = "Current policy version and rules")
    public CurrentPolicy current() {
        long version = service.currentVersion();
        return new CurrentPolicy(version, service.rulesOf(version), cache.isStoreReachable());
    }

    @GetMapping("/versions")
    public PageResponse<PolicyVersionView> versions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.versionHistory(Paging.page(page), Paging.size(size)));
    }

    @GetMapping("/versions/{version}")
    public List<PolicyRule> version(@PathVariable long version) {
        return service.rulesOf(version);
    }

    @PostMapping("/publish")
    @Operation(summary = "Publish a new policy version (takes effect within 10 s)")
    public Map<String, Object> publish(@Valid @RequestBody PublishRequest request,
                                       Authentication authentication) {
        long version = service.publish(request.expectedVersion(), request.rules(),
                authentication.getName(), request.comment());
        return Map.of("publishedVersion", version);
    }

    @PostMapping("/rollback")
    public Map<String, Object> rollback(@Valid @RequestBody RollbackRequest request,
                                        Authentication authentication) {
        return Map.of("publishedVersion",
                service.rollback(request.targetVersion(), authentication.getName()));
    }

    @PostMapping("/playground")
    @Operation(summary = "FR9: evaluate a sample call against current or draft policies")
    public PlaygroundResponse playground(@Valid @RequestBody PlaygroundRequest request) {
        PolicyRequest call = new PolicyRequest(
                request.agentId(), request.toolName(), request.arguments(), request.endUserId());
        List<PolicyRule> rules;
        String source;
        PolicyEngine engine = new PolicyEngine();
        if (request.draftRules() != null) {
            PersistentPolicyService.validate(request.draftRules());
            rules = request.draftRules();
            source = "DRAFT";
            engine.replacePolicies(1, rules);
        } else {
            long version = service.currentVersion();
            rules = service.rulesOf(version);
            source = "CURRENT";
            if (version > 0) {
                engine.replacePolicies(version, rules);
            }
        }
        PolicyDecision decision = engine.evaluate(call);
        return new PlaygroundResponse(
                source,
                decision,
                find(rules, decision.ruleId()),
                find(rules, decision.dryRunRuleId()),
                true);
    }

    private static PolicyRule find(List<PolicyRule> rules, String id) {
        if (id == null) {
            return null;
        }
        return rules.stream().filter(rule -> rule.id().equals(id)).findFirst().orElse(null);
    }
}
