package com.agentgate.agentgate.approval;

import com.agentgate.agentgate.common.PageResponse;
import com.agentgate.agentgate.common.Paging;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/approvals")
@Tag(name = "Approvals", description = "FR4 human approval of high-risk calls")
@PreAuthorize("hasAnyAuthority('SCOPE_agentgate.approvals', 'SCOPE_agentgate.registry.admin')")
public class ApprovalController {

    public record ApproveRequest(Map<String, Object> editedArguments, @Size(max = 500) String note) {
    }

    public record RejectRequest(@Size(max = 500) String note) {
    }

    private final ApprovalService approvals;

    public ApprovalController(ApprovalService approvals) {
        this.approvals = approvals;
    }

    @GetMapping
    @Operation(summary = "List approvals, newest first (default: PENDING)")
    public PageResponse<ApprovalRequest> list(
            @RequestParam(defaultValue = "PENDING") String state,
            @RequestParam(required = false) String agentId,
            @RequestParam(required = false) String toolName,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        ApprovalState filter = "ALL".equalsIgnoreCase(state) ? null : ApprovalState.valueOf(state);
        int p = Paging.page(page);
        int s = Paging.size(size);
        return PageResponse.of(approvals.page(filter, agentId, toolName, p, s), p, s,
                approvals.count(filter, agentId, toolName));
    }

    @GetMapping("/{id}")
    public ApprovalRequest get(@PathVariable UUID id) {
        return approvals.get(id);
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approve, optionally replacing the arguments, then execute")
    public ApprovalRequest approve(@PathVariable UUID id,
                                   @Valid @RequestBody(required = false) ApproveRequest request,
                                   Authentication authentication) {
        return approvals.approve(id, authentication.getName(),
                request == null ? null : request.editedArguments(),
                request == null ? null : request.note());
    }

    @PostMapping("/{id}/reject")
    public ApprovalRequest reject(@PathVariable UUID id,
                                  @Valid @RequestBody(required = false) RejectRequest request,
                                  Authentication authentication) {
        return approvals.reject(id, authentication.getName(), request == null ? null : request.note());
    }
}
