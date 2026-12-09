package com.agentgate.agentgate.registry.entity;

import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "registered_tools")
public class ToolEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

    @Column(name = "name", length = 120, nullable = false, unique = true)
    private String name;

    @Column(name = "description", length = 500, nullable = false)
    private String description;

    @Column(name = "endpoint_url", length = 2048, nullable = false)
    private String endpointUrl;

    @Column(name = "input_schema", columnDefinition = "TEXT", nullable = false)
    private String inputSchema;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", length = 16, nullable = false)
    private RiskLevel riskLevel;

    @Column(name = "owning_team", length = 120, nullable = false)
    private String owningTeam;

    @Enumerated(EnumType.STRING)
    @Column(name = "tool_type", length = 16, nullable = false)
    private ToolType toolType;

    @Column(name = "http_method", length = 8, nullable = false)
    private String httpMethod;

    @Column(name = "write_operation", nullable = false)
    private boolean writeOperation;

    @Column(name = "timeout_ms", nullable = false)
    private int timeoutMs;

    @Column(name = "remote_tool_name", length = 120)
    private String remoteToolName;

    protected ToolEntity() {
    }

    public ToolEntity(ToolDefinition tool) {
        this.id = tool.id();
        this.name = tool.name();
        this.description = tool.description();
        this.endpointUrl = tool.endpointUrl();
        this.inputSchema = tool.inputSchema();
        this.riskLevel = tool.riskLevel();
        this.owningTeam = tool.owningTeam();
        this.toolType = tool.toolType();
        this.httpMethod = tool.httpMethod();
        this.writeOperation = tool.writeOperation();
        this.timeoutMs = tool.timeoutMs();
        this.remoteToolName = tool.remoteToolName();
    }

    public ToolDefinition toDefinition() {
        return new ToolDefinition(
                id, name, description, endpointUrl, inputSchema, riskLevel,
                owningTeam, toolType, httpMethod, writeOperation, timeoutMs,
                remoteToolName);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setRiskLevel(RiskLevel riskLevel) {
        this.riskLevel = riskLevel;
    }

    public void setOwningTeam(String owningTeam) {
        this.owningTeam = owningTeam;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setWriteOperation(boolean writeOperation) {
        this.writeOperation = writeOperation;
    }

    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = timeoutMs;
    }
}
