
-- AgentGate Migration V1
-- Creates the registered_tools table.

CREATE TABLE registered_tools (

    id VARCHAR(36) NOT NULL,

    name VARCHAR(120) NOT NULL,

    description VARCHAR(500) NOT NULL,

    endpoint_url VARCHAR(2048) NOT NULL,

    input_schema TEXT NOT NULL,

    risk_level VARCHAR(16) NOT NULL,

    owning_team VARCHAR(120) NOT NULL,

    tool_type VARCHAR(16) NOT NULL,

    CONSTRAINT registered_tools_pkey
        PRIMARY KEY (id),

    CONSTRAINT registered_tools_name_key
        UNIQUE (name),

    CONSTRAINT valid_risk_level
        CHECK (
            risk_level IN ('LOW', 'MEDIUM', 'HIGH')
        ),

    CONSTRAINT valid_tool_type
        CHECK (
            tool_type IN ('REST', 'MCP')
        )
);
