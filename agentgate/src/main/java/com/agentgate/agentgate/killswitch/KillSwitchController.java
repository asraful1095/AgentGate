package com.agentgate.agentgate.killswitch;

import com.agentgate.agentgate.common.PageResponse;
import com.agentgate.agentgate.common.Paging;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/kill-switches")
@Tag(name = "Kill switch", description = "FR8 disable an agent, a tool or all write tools")
@PreAuthorize("hasAuthority('SCOPE_agentgate.registry.admin')")
public class KillSwitchController {

    public record ActivateRequest(
            @NotNull KillSwitchScope scope,
            @Size(max = 120) String target,
            @Size(max = 500) String reason) {
    }

    private final KillSwitchService service;

    public KillSwitchController(KillSwitchService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<KillSwitch> list(
            @RequestParam(defaultValue = "true") boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        int p = Paging.page(page);
        int s = Paging.size(size);
        return PageResponse.of(service.page(active, p, s), p, s, service.count(active));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Activate a kill switch; pending approvals it covers are cancelled")
    public KillSwitchService.Activation activate(@Valid @RequestBody ActivateRequest request,
                                                 Authentication authentication) {
        return service.activate(request.scope(), request.target(), request.reason(),
                authentication.getName());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Release a kill switch")
    public KillSwitch release(@PathVariable long id, Authentication authentication) {
        return service.release(id, authentication.getName());
    }
}
