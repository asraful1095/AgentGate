CREATE TABLE executed_approvals (
    approval_id UUID PRIMARY KEY
        REFERENCES approval_requests(id),
    agent_id VARCHAR(120) NOT NULL,
    tool_name VARCHAR(120) NOT NULL,
    executed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
