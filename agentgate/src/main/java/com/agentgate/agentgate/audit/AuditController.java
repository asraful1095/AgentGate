package com.agentgate.agentgate.audit;

import com.agentgate.agentgate.common.PageResponse;
import com.agentgate.agentgate.common.Paging;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/audit")
@Tag(name = "Audit", description = "FR7 searchable, exportable, tamper-evident audit trail")
@PreAuthorize("hasAuthority('SCOPE_agentgate.registry.admin')")
public class AuditController {

    private final AuditService audit;

    public AuditController(AuditService audit) {
        this.audit = audit;
    }

    @GetMapping
    @Operation(summary = "Search audit records (newest first)")
    public PageResponse<AuditRecord> search(
            @RequestParam(required = false) String agentId,
            @RequestParam(required = false) String endUserId,
            @RequestParam(required = false) String toolName,
            @RequestParam(required = false) String decision,
            @RequestParam(required = false) String ruleId,
            @RequestParam(required = false) UUID callId,
            @RequestParam(required = false) UUID approvalId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        AuditQuery query = new AuditQuery(agentId, endUserId, toolName, decision, ruleId,
                callId, approvalId, from, to);
        int p = Paging.page(page);
        int s = Paging.size(size);
        return PageResponse.of(audit.search(query, p, s), p, s, audit.count(query));
    }

    @GetMapping("/calls/{callId}")
    @Operation(summary = "QA3: everything about one call - who, for whom, what, which rule")
    public List<AuditRecord> call(@PathVariable UUID callId) {
        return audit.forCall(callId);
    }

    @GetMapping("/verify")
    @Operation(summary = "Recompute the hash chain and report the first tampered row")
    public ResponseEntity<AuditService.Verification> verify() {
        AuditService.Verification result = audit.verify();
        return ResponseEntity.status(result.valid() ? 200 : 409).body(result);
    }

    @GetMapping("/export")
    @Operation(summary = "Export matching records as CSV or JSON lines")
    public void export(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) String agentId,
            @RequestParam(required = false) String endUserId,
            @RequestParam(required = false) String toolName,
            @RequestParam(required = false) String decision,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            HttpServletResponse response) throws IOException {
        if (!"csv".equals(format) && !"jsonl".equals(format)) {
            throw new IllegalArgumentException("format must be csv or jsonl");
        }
        response.setContentType("csv".equals(format) ? "text/csv" : "application/x-ndjson");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition",
                "attachment; filename=\"agentgate-audit." + format + "\"");
        audit.export(new AuditQuery(agentId, endUserId, toolName, decision, null, null, null, from, to),
                format, response.getWriter());
    }
}
