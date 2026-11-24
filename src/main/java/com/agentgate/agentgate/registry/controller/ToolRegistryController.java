
package com.agentgate.agentgate.registry.controller;

import com.agentgate.agentgate.registry.dto.RegisterToolRequest;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.service.ToolRegistryService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tools")
public class ToolRegistryController {

    private final ToolRegistryService service;

    public ToolRegistryController(
            ToolRegistryService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ToolDefinition register(
            @Valid @RequestBody RegisterToolRequest request) {

        return service.register(request);
    }

    @GetMapping
    public List<ToolDefinition> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public ToolDefinition findById(
            @PathVariable String id) {

        return service.findById(id);
    }
}
