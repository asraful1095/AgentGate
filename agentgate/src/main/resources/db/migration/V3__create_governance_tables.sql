CREATE TABLE governance_state (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    killed BOOLEAN NOT NULL DEFAULT FALSE
);

INSERT INTO governance_state(id, killed) VALUES (1, FALSE);

CREATE TABLE approval_requests (
    id UUID PRIMARY KEY,
    agent_id VARCHAR(120) NOT NULL,
    tool_name VARCHAR(120) NOT NULL,
    policy_version BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL
        CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_at TIMESTAMPTZ,
    decided_by VARCHAR(120)
);

CREATE INDEX idx_approvals_status
ON approval_requests(status);
