package com.agentgate.agentgate.registry.service;

import com.agentgate.agentgate.common.AgentGateProperties;
import com.agentgate.agentgate.registry.ToolRegistryChangedEvent;
import com.agentgate.agentgate.registry.dto.RegisterToolRequest;
import com.agentgate.agentgate.registry.dto.UpdateToolRequest;
import com.agentgate.agentgate.registry.entity.ToolEntity;
import com.agentgate.agentgate.registry.exception.DuplicateToolException;
import com.agentgate.agentgate.registry.exception.ToolNotFoundException;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.repository.ToolRepository;
import com.agentgate.agentgate.registry.validation.ToolInputValidator;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ToolRegistryService {

    private final ToolRepository repository;
    private final ApplicationEventPublisher events;
    private final Set<String> allowedInternalHosts;

    public ToolRegistryService(
            ToolRepository repository,
            ApplicationEventPublisher events,
            AgentGateProperties properties) {
        this.repository = repository;
        this.events = events;
        this.allowedInternalHosts = properties.registry()
                .allowedInternalHosts()
                .stream()
                .map(host -> host.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Transactional
    public ToolDefinition register(RegisterToolRequest request) {
        ToolInputValidator.validate(request, allowedInternalHosts);
        if (repository.existsByName(request.name())) {
            throw new DuplicateToolException(request.name());
        }
        ToolDefinition definition = new ToolDefinition(
                UUID.randomUUID().toString(),
                request.name(),
                request.description(),
                request.endpointUrl(),
                request.inputSchema(),
                request.riskLevel(),
                request.owningTeam(),
                request.toolType(),
                request.effectiveHttpMethod(),
                request.effectiveWriteOperation(),
                request.effectiveTimeoutMs(),
                request.remoteToolName());
        try {
            ToolEntity saved = repository.saveAndFlush(new ToolEntity(definition));
            events.publishEvent(new ToolRegistryChangedEvent(saved.getName()));
            return saved.toDefinition();
        } catch (DataIntegrityViolationException exception) {
            if (repository.existsByName(request.name())) {
                throw new DuplicateToolException(request.name());
            }
            throw exception;
        }
    }

    @Transactional
    public ToolDefinition update(String id, UpdateToolRequest request) {
        ToolEntity entity = repository.findById(id)
                .orElseThrow(() -> new ToolNotFoundException(id));
        if (request.riskLevel() != null) {
            entity.setRiskLevel(request.riskLevel());
        }
        if (request.owningTeam() != null) {
            entity.setOwningTeam(request.owningTeam());
        }
        if (request.description() != null) {
            entity.setDescription(request.description());
        }
        if (request.writeOperation() != null) {
            entity.setWriteOperation(request.writeOperation());
        }
        if (request.timeoutMs() != null) {
            entity.setTimeoutMs(request.timeoutMs());
        }
        ToolEntity saved = repository.saveAndFlush(entity);
        events.publishEvent(new ToolRegistryChangedEvent(saved.getName()));
        return saved.toDefinition();
    }

    @Transactional
    public void delete(String id) {
        ToolEntity entity = repository.findById(id)
                .orElseThrow(() -> new ToolNotFoundException(id));
        repository.delete(entity);
        events.publishEvent(new ToolRegistryChangedEvent(entity.getName()));
    }

    @Transactional(readOnly = true)
    public List<ToolDefinition> findAll() {
        return repository.findAll(Sort.by("name"))
                .stream()
                .map(ToolEntity::toDefinition)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ToolDefinition> findPage(int page, int size) {
        return repository.findAll(PageRequest.of(page, size, Sort.by("name")))
                .map(ToolEntity::toDefinition);
    }

    @Transactional(readOnly = true)
    public ToolDefinition findById(String id) {
        return repository.findById(id)
                .map(ToolEntity::toDefinition)
                .orElseThrow(() -> new ToolNotFoundException(id));
    }
}
