package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.approval.ApprovalRequest;
import com.agentgate.agentgate.approval.ApprovalService;
import com.agentgate.agentgate.common.Json;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST entry point for agents (the MCP endpoint is the other one).
 * The optional X-On-Behalf-Of header names the end user (FR2).
 */
@RestController
@RequestMapping("/api/gateway")
@Tag(name = "Gateway", description = "Agents call governed tools here")
@PreAuthorize("hasAuthority('SCOPE_agentgate.tools.read')")
public class GatewayController {

    public static final String ON_BEHALF_OF = "X-On-Behalf-Of";

    public record CallRequest(
            @NotBlank @Size(max = 120) @Pattern(regexp = "^[a-z][a-z0-9_]*$") String toolName,
            Map<String, Object> arguments) {
    }

    public record ToolView(String name, String description, Object inputSchema, String riskLevel) {
    }

    public record ApprovalStatus(UUID approvalId, String state, String toolName,
                                 Instant expiresAt, String note, Object result) {
    }

    private final GatewayService gateway;
    private final ToolDirectory directory;
    private final ApprovalService approvals;

    public GatewayController(GatewayService gateway, ToolDirectory directory,
                             ApprovalService approvals) {
        this.gateway = gateway;
        this.directory = directory;
        this.approvals = approvals;
    }

    @PostMapping("/calls")
    @Operation(summary = "Make one governed tool call")
    public ResponseEntity<CallOutcome> call(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "End user the agent acts for")
            @RequestHeader(name = ON_BEHALF_OF, required = false) String onBehalfOf,
            @Valid @RequestBody CallRequest request) {
        ToolCall call = ToolCall.of(gateway.contextFor(jwt.getSubject(), onBehalfOf),
                request.toolName(), request.arguments());
        CallOutcome outcome = gateway.handle(call);
        return ResponseEntity.status(outcome.httpStatus()).body(outcome);
    }

    @GetMapping("/calls/{approvalId}")
    @Operation(summary = "Result of a call that was held for approval")
    public ApprovalStatus status(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID approvalId) {
        ApprovalRequest approval = approvals.getForAgent(approvalId, jwt.getSubject());
        return new ApprovalStatus(approval.id(), approval.state().name(), approval.toolName(),
                approval.expiresAt(), approval.note(), approval.result());
    }

    @GetMapping("/tools")
    @Operation(summary = "Tools this agent may call right now")
    public List<ToolView> tools(@AuthenticationPrincipal Jwt jwt) {
        return directory.visibleTo(jwt.getSubject()).stream()
                .map(tool -> new ToolView(tool.name(), tool.description(),
                        Json.read(tool.inputSchema()), tool.riskLevel().name()))
                .toList();
    }
}
