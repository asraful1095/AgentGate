package com.agentgate.agentgate.policy.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "policy_versions")
public class PolicyVersionEntity {

    @Id
    private Long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by")
    private String createdBy;

    @Column(name = "comment")
    private String comment;

    protected PolicyVersionEntity() {
    }

    public PolicyVersionEntity(long version) {
        this(version, null, null);
    }

    public PolicyVersionEntity(long version, String createdBy, String comment) {
        this.version = version;
        this.createdAt = Instant.now();
        this.createdBy = createdBy;
        this.comment = comment;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public String getComment() {
        return comment;
    }
}
