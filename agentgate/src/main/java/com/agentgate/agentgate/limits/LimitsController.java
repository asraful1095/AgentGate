package com.agentgate.agentgate.limits;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/limits")
@Tag(name = "Limits", description = "FR6 limit status and reset after an investigated alert")
@PreAuthorize("hasAuthority('SCOPE_agentgate.registry.admin')")
public class LimitsController {

    private final RateLimiter rateLimiter;
    private final BlastRadiusLimiter blastRadius;

    public LimitsController(RateLimiter rateLimiter, BlastRadiusLimiter blastRadius) {
        this.rateLimiter = rateLimiter;
        this.blastRadius = blastRadius;
    }

    @GetMapping("/agents/{agentId}")
    public Map<String, Object> agent(@PathVariable String agentId) {
        return Map.of("agentId", agentId,
                "writesInLastHour", blastRadius.used(agentId),
                "writeCapPerHour", blastRadius.limit());
    }

    @PostMapping("/reset")
    @Operation(summary = "Clear in-memory rate-limit and blast-radius windows")
    public Map<String, Object> reset() {
        rateLimiter.reset();
        blastRadius.reset();
        return Map.of("reset", true);
    }
}
