package com.agentgate.agentgate.policy.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "policy_rules")
public class PolicyRuleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_version", nullable = false)
    private Long policyVersion;

    @Column(name = "rule_id", nullable = false)
    private String ruleId;

    @Column(name = "agent_id", nullable = false)
    private String agentId;

    @Column(name = "tool_name", nullable = false)
    private String toolName;

    @Column(nullable = false)
    private String effect;

    @Column(name = "max_amount_bdt")
    private BigDecimal maxAmountBdt;

    @Column(name = "mode", nullable = false)
    private String mode;

    @Column(name = "amount_field")
    private String amountField;

    @Column(name = "owner_field")
    private String ownerField;

    @Column(name = "end_user")
    private String endUser;

    protected PolicyRuleEntity() {
    }

    public PolicyRuleEntity(
            long version,
            String ruleId,
            String agentId,
            String toolName,
            String effect,
            BigDecimal maxAmountBdt,
            String mode,
            String amountField,
            String ownerField,
            String endUser) {
        this.policyVersion = version;
        this.ruleId = ruleId;
        this.agentId = agentId;
        this.toolName = toolName;
        this.effect = effect;
        this.maxAmountBdt = maxAmountBdt;
        this.mode = mode;
        this.amountField = amountField;
        this.ownerField = ownerField;
        this.endUser = endUser;
    }

    public Long getPolicyVersion() {
        return policyVersion;
    }

    public String getRuleId() {
        return ruleId;
    }

    public String getAgentId() {
        return agentId;
    }

    public String getToolName() {
        return toolName;
    }

    public String getEffect() {
        return effect;
    }

    public BigDecimal getMaxAmountBdt() {
        return maxAmountBdt;
    }

    public String getMode() {
        return mode;
    }

    public String getAmountField() {
        return amountField;
    }

    public String getOwnerField() {
        return ownerField;
    }

    public String getEndUser() {
        return endUser;
    }
}
