CREATE TABLE agent_tool_quota (
    agent_id VARCHAR(120) NOT NULL,
    tool_name VARCHAR(120) NOT NULL,
    usage_date DATE NOT NULL,
    used_count INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (agent_id, tool_name, usage_date),
    CHECK (used_count >= 0)
);

CREATE TABLE audit_chain_head (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    last_hash VARCHAR(64) NOT NULL
);

INSERT INTO audit_chain_head(id, last_hash)
VALUES (1, repeat('0', 64));

CREATE TABLE governance_audit (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    agent_id VARCHAR(120) NOT NULL,
    tool_name VARCHAR(120) NOT NULL,
    decision VARCHAR(40) NOT NULL,
    previous_hash VARCHAR(64) NOT NULL,
    entry_hash VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
