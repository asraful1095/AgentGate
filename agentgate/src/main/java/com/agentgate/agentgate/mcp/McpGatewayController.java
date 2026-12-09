package com.agentgate.agentgate.mcp;

import com.agentgate.agentgate.approval.ApprovalRequest;
import com.agentgate.agentgate.approval.ApprovalService;
import com.agentgate.agentgate.common.Json;
import com.agentgate.agentgate.common.NotFoundException;
import com.agentgate.agentgate.gateway.CallOutcome;
import com.agentgate.agentgate.gateway.GatewayController;
import com.agentgate.agentgate.gateway.GatewayService;
import com.agentgate.agentgate.gateway.Outcome;
import com.agentgate.agentgate.gateway.ToolCall;
import com.agentgate.agentgate.gateway.ToolDirectory;
import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The single MCP endpoint agents connect to (FR1), Streamable HTTP
 * transport in its stateless JSON-response form. tools/list returns only
 * the tools this agent may call now; tools/call runs the full governance
 * pipeline. Held calls return their approval ID; the built-in tool
 * {@code agentgate_call_status} lets the agent fetch the final result.
 * See ADR-0002 for why this is hand-rolled instead of the Spring AI server.
 */
@RestController
@RequestMapping("/mcp")
@Tag(name = "MCP", description = "Model Context Protocol endpoint for agents")
@PreAuthorize("hasAuthority('SCOPE_agentgate.tools.read')")
public class McpGatewayController {

    static final String STATUS_TOOL = "agentgate_call_status";
    static final Set<String> SUPPORTED_VERSIONS = Set.of("2025-06-18", "2025-03-26", "2024-11-05");
    static final String LATEST = "2025-06-18";

    private final GatewayService gateway;
    private final ToolDirectory directory;
    private final ApprovalService approvals;

    public McpGatewayController(GatewayService gateway, ToolDirectory directory,
                                ApprovalService approvals) {
        this.gateway = gateway;
        this.directory = directory;
        this.approvals = approvals;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "JSON-RPC 2.0: initialize, ping, tools/list, tools/call")
    public ResponseEntity<Object> post(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = GatewayController.ON_BEHALF_OF, required = false) String onBehalfOf,
            @RequestBody Object body) {
        if (!(body instanceof Map<?, ?> raw)) {
            return ResponseEntity.ok(error(null, -32600, "Batch requests are not supported"));
        }
        Map<String, Object> message = cast(raw);
        Object id = message.get("id");
        Object method = message.get("method");
        if (!"2.0".equals(message.get("jsonrpc")) || !(method instanceof String name)) {
            return ResponseEntity.ok(error(id, -32600, "Invalid JSON-RPC request"));
        }
        if (id == null) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).build();
        }
        Map<String, Object> params = cast(message.get("params"));
        try {
            return switch (name) {
                case "initialize" -> ResponseEntity.ok()
                        .header("Mcp-Session-Id", UUID.randomUUID().toString())
                        .body(result(id, initialize(params)));
                case "ping" -> ResponseEntity.ok(result(id, Map.of()));
                case "tools/list" -> ResponseEntity.ok(result(id, listTools(jwt.getSubject())));
                case "tools/call" -> ResponseEntity.ok(result(id, callTool(jwt, onBehalfOf, params)));
                default -> ResponseEntity.ok(error(id, -32601, "Method not found: " + name));
            };
        } catch (IllegalArgumentException | NotFoundException exception) {
            return ResponseEntity.ok(error(id, -32602, exception.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<Void> noStream() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).build();
    }

    @DeleteMapping
    public ResponseEntity<Void> endSession() {
        return ResponseEntity.ok().build();
    }

    private Map<String, Object> initialize(Map<String, Object> params) {
        Object requested = params.get("protocolVersion");
        String version = requested != null && SUPPORTED_VERSIONS.contains(requested.toString())
                ? requested.toString() : LATEST;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("protocolVersion", version);
        result.put("capabilities", Map.of("tools", Map.of("listChanged", false)));
        result.put("serverInfo", Map.of("name", "agentgate", "version", "1.0.0"));
        result.put("instructions", "Every call is policy-checked, rate-limited and audited. "
                + "Calls to high-risk tools return PENDING_APPROVAL with an approvalId; "
                + "use the " + STATUS_TOOL + " tool to get the final result.");
        return result;
    }

    private Map<String, Object> listTools(String agentId) {
        List<Map<String, Object>> tools = new ArrayList<>();
        for (ToolDefinition tool : directory.visibleTo(agentId)) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", tool.name());
            entry.put("description", tool.description()
                    + (tool.riskLevel() == RiskLevel.HIGH ? " [requires human approval]" : ""));
            entry.put("inputSchema", Json.read(tool.inputSchema()));
            entry.put("annotations", Map.of(
                    "readOnlyHint", !tool.writeOperation(),
                    "destructiveHint", tool.writeOperation() && tool.riskLevel() != RiskLevel.LOW));
            tools.add(entry);
        }
        tools.add(Map.of(
                "name", STATUS_TOOL,
                "description", "Get the state and result of a call held for human approval",
                "inputSchema", Map.of(
                        "type", "object",
                        "properties", Map.of("approvalId", Map.of("type", "string")),
                        "required", List.of("approvalId"),
                        "additionalProperties", false),
                "annotations", Map.of("readOnlyHint", true)));
        return Map.of("tools", tools);
    }

    private Map<String, Object> callTool(Jwt jwt, String onBehalfOfHeader, Map<String, Object> params) {
        Object nameValue = params.get("name");
        if (!(nameValue instanceof String toolName) || toolName.isBlank()) {
            throw new IllegalArgumentException("params.name is required");
        }
        Map<String, Object> arguments = cast(params.get("arguments"));
        if (STATUS_TOOL.equals(toolName)) {
            return status(jwt.getSubject(), arguments);
        }
        Object metaUser = cast(params.get("_meta")).get("agentgate/onBehalfOf");
        String endUser = metaUser != null ? metaUser.toString() : onBehalfOfHeader;
        CallOutcome outcome = gateway.handle(ToolCall.of(
                gateway.contextFor(jwt.getSubject(), endUser), toolName, arguments));
        Map<String, Object> structured = Json.readMap(Json.write(outcome));
        boolean isError = outcome.outcome() != Outcome.EXECUTED
                && outcome.outcome() != Outcome.PENDING_APPROVAL;
        return toolResult(structured, isError || (outcome.toolStatus() != null && outcome.toolStatus() >= 400));
    }

    private Map<String, Object> status(String agentId, Map<String, Object> arguments) {
        Object id = arguments.get("approvalId");
        if (id == null) {
            throw new IllegalArgumentException("approvalId is required");
        }
        UUID approvalId;
        try {
            approvalId = UUID.fromString(id.toString());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("approvalId must be a UUID");
        }
        ApprovalRequest approval = approvals.getForAgent(approvalId, agentId);
        Map<String, Object> structured = new LinkedHashMap<>();
        structured.put("approvalId", approval.id().toString());
        structured.put("state", approval.state().name());
        structured.put("toolName", approval.toolName());
        structured.put("expiresAt", approval.expiresAt().toString());
        structured.put("note", approval.note());
        structured.put("result", approval.result());
        boolean isError = switch (approval.state()) {
            case REJECTED, EXPIRED, CANCELLED, FAILED -> true;
            default -> false;
        };
        return toolResult(structured, isError);
    }

    private static Map<String, Object> toolResult(Map<String, Object> structured, boolean isError) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", List.of(Map.of("type", "text", "text", Json.write(structured))));
        result.put("structuredContent", structured);
        result.put("isError", isError);
        return result;
    }

    private static Map<String, Object> result(Object id, Object result) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("result", result);
        return response;
    }

    private static Map<String, Object> error(Object id, int code, String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("error", Map.of("code", code, "message", message == null ? "error" : message));
        return response;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }
}
