package com.agentgate.agentgate.registry.controller;

import com.agentgate.agentgate.common.PageResponse;
import com.agentgate.agentgate.common.Paging;
import com.agentgate.agentgate.registry.dto.OpenApiImportRequest;
import com.agentgate.agentgate.registry.dto.OpenApiImportResult;
import com.agentgate.agentgate.registry.dto.RegisterToolRequest;
import com.agentgate.agentgate.registry.dto.UpdateToolRequest;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.service.OpenApiImporter;
import com.agentgate.agentgate.registry.service.ToolRegistryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tools")
@Tag(name = "Tool registry", description = "FR1: register REST and MCP tools")
@PreAuthorize("hasAuthority('SCOPE_agentgate.registry.admin')")
public class ToolRegistryController {

    private final ToolRegistryService service;
    private final OpenApiImporter importer;

    public ToolRegistryController(ToolRegistryService service, OpenApiImporter importer) {
        this.service = service;
        this.importer = importer;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register one REST or MCP tool")
    public ToolDefinition register(@Valid @RequestBody RegisterToolRequest request) {
        return service.register(request);
    }

    @PostMapping("/import/openapi")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Import every operation of an OpenAPI 3 document as tools")
    public OpenApiImportResult importOpenApi(@Valid @RequestBody OpenApiImportRequest request) {
        return importer.importSpec(request);
    }

    @GetMapping
    @Operation(summary = "List tools (paginated)")
    public PageResponse<ToolDefinition> findAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(service.findPage(Paging.page(page), Paging.size(size)));
    }

    @GetMapping("/{id}")
    public ToolDefinition findById(@PathVariable String id) {
        return service.findById(id);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Change risk level, team, description, write flag or timeout")
    public ToolDefinition update(@PathVariable String id, @Valid @RequestBody UpdateToolRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.delete(id);
    }
}
