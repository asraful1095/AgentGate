package com.agentgate.agentgate.agents;

import com.agentgate.agentgate.common.Clearance;
import com.agentgate.agentgate.common.PageResponse;
import com.agentgate.agentgate.common.Paging;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/agents")
@Tag(name = "Agents", description = "FR2/FR5 agent clearance")
@PreAuthorize("hasAuthority('SCOPE_agentgate.registry.admin')")
public class AgentController {

    public record AgentProfileRequest(
            @Size(max = 200) String displayName,
            @NotNull Clearance clearance) {
    }

    private final AgentDirectory directory;

    public AgentController(AgentDirectory directory) {
        this.directory = directory;
    }

    @GetMapping
    public PageResponse<AgentProfile> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        int p = Paging.page(page);
        int s = Paging.size(size);
        return PageResponse.of(directory.page(p, s), p, s, directory.count());
    }

    @GetMapping("/{agentId}")
    public AgentProfile get(@PathVariable String agentId) {
        return directory.get(agentId);
    }

    @PutMapping("/{agentId}")
    public AgentProfile put(
            @PathVariable @Pattern(regexp = "^[A-Za-z0-9._-]{1,120}$") String agentId,
            @Valid @RequestBody AgentProfileRequest request,
            Authentication authentication) {
        return directory.upsert(agentId, request.displayName(), request.clearance(),
                authentication.getName());
    }
}
