package com.agentgate.agentgate.health;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/health/tools")
@Tag(name = "Tool health", description = "FR10 circuit-breaker state per tool")
@PreAuthorize("hasAuthority('SCOPE_agentgate.registry.admin')")
public class ToolHealthController {

    private final ToolHealthService health;

    public ToolHealthController(ToolHealthService health) {
        this.health = health;
    }

    @GetMapping
    public List<ToolHealthService.ToolHealth> all() {
        return health.all();
    }

    @PostMapping("/{toolName}/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@PathVariable String toolName) {
        health.reset(toolName);
    }
}
