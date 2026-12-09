-- AgentGate Migration V7
-- Completes the governance model: invocation metadata on tools (FR1, FR10),
-- richer policy conditions and dry-run mode (FR3), the full approval
-- lifecycle (FR4), scoped kill switches (FR8), agent clearance (FR5),
-- alerts (FR6) and a complete, hash-chained audit record (FR7).

-- ---------------------------------------------------------------------
-- FR1 / FR10  Tool registry: how to call a tool and how long to wait
-- ---------------------------------------------------------------------
ALTER TABLE registered_tools
    ADD COLUMN http_method VARCHAR(8) NOT NULL DEFAULT 'POST',
    ADD COLUMN write_operation BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN timeout_ms INTEGER NOT NULL DEFAULT 3000,
    ADD COLUMN remote_tool_name VARCHAR(120),
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE registered_tools
    ADD CONSTRAINT valid_http_method
        CHECK (http_method IN ('GET', 'POST', 'PUT', 'PATCH', 'DELETE')),
    ADD CONSTRAINT valid_timeout
        CHECK (timeout_ms BETWEEN 100 AND 60000);

-- ---------------------------------------------------------------------
-- FR3  Policies: wildcard agents/tools, owner and end-user conditions,
--      configurable amount field, dry-run mode, version metadata
-- ---------------------------------------------------------------------
ALTER TABLE policy_versions
    ADD COLUMN created_by VARCHAR(120),
    ADD COLUMN comment VARCHAR(500);

ALTER TABLE policy_rules
    ADD COLUMN mode VARCHAR(10) NOT NULL DEFAULT 'ENFORCE',
    ADD COLUMN amount_field VARCHAR(64),
    ADD COLUMN owner_field VARCHAR(64),
    ADD COLUMN end_user VARCHAR(120);

ALTER TABLE policy_rules
    ADD CONSTRAINT ck_policy_mode CHECK (mode IN ('ENFORCE', 'DRY_RUN'));

-- ---------------------------------------------------------------------
-- FR4  Approval lifecycle (state machine lives in ApprovalState)
-- ---------------------------------------------------------------------
ALTER TABLE approval_requests
    DROP CONSTRAINT IF EXISTS approval_requests_status_check;

ALTER TABLE approval_requests
    ADD CONSTRAINT approval_requests_status_check
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'EXPIRED',
                          'CANCELLED', 'EXECUTED', 'FAILED'));

ALTER TABLE approval_requests
    ADD COLUMN call_id UUID,
    ADD COLUMN end_user_id VARCHAR(120),
    ADD COLUMN rule_id VARCHAR(120),
    ADD COLUMN arguments_json TEXT,
    ADD COLUMN edited_arguments_json TEXT,
    ADD COLUMN result_json TEXT,
    ADD COLUMN decision_note VARCHAR(500),
    ADD COLUMN expires_at TIMESTAMPTZ;

UPDATE approval_requests
SET expires_at = created_at + INTERVAL '15 minutes'
WHERE expires_at IS NULL;

ALTER TABLE approval_requests
    ALTER COLUMN expires_at SET NOT NULL;

CREATE INDEX idx_approvals_expiry
    ON approval_requests(expires_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_approvals_agent ON approval_requests(agent_id);
CREATE INDEX idx_approvals_tool ON approval_requests(tool_name);

-- ---------------------------------------------------------------------
-- FR8  Scoped kill switches replace the single global flag
-- ---------------------------------------------------------------------
CREATE TABLE kill_switches (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    scope VARCHAR(16) NOT NULL
        CHECK (scope IN ('GLOBAL', 'AGENT', 'TOOL', 'ALL_WRITES')),
    target VARCHAR(120),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    reason VARCHAR(500),
    created_by VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    released_by VARCHAR(120),
    released_at TIMESTAMPTZ,
    CONSTRAINT ck_kill_target CHECK (
        (scope IN ('GLOBAL', 'ALL_WRITES') AND target IS NULL)
        OR (scope IN ('AGENT', 'TOOL') AND target IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_kill_switch_active
    ON kill_switches(scope, COALESCE(target, ''))
    WHERE active;

INSERT INTO kill_switches(scope, reason, created_by)
SELECT 'GLOBAL', 'Migrated from governance_state', 'migration-v7'
FROM governance_state
WHERE killed;

DROP TABLE governance_state;

-- ---------------------------------------------------------------------
-- FR2 / FR5  Agent profiles: clearance drives result redaction
-- ---------------------------------------------------------------------
CREATE TABLE agent_profiles (
    agent_id VARCHAR(120) PRIMARY KEY,
    display_name VARCHAR(200),
    clearance VARCHAR(16) NOT NULL DEFAULT 'PUBLIC'
        CHECK (clearance IN ('PUBLIC', 'INTERNAL', 'CONFIDENTIAL')),
    updated_by VARCHAR(120),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- ---------------------------------------------------------------------
-- FR6  Alerts raised by limit breaches
-- ---------------------------------------------------------------------
CREATE TABLE alerts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kind VARCHAR(40) NOT NULL,
    agent_id VARCHAR(120),
    tool_name VARCHAR(120),
    message VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    acknowledged_by VARCHAR(120),
    acknowledged_at TIMESTAMPTZ
);

CREATE INDEX idx_alerts_created ON alerts(created_at DESC);

-- ---------------------------------------------------------------------
-- FR7  Complete audit record. hash_version 1 rows (written before V7)
--      keep their original hash payload so the existing chain verifies.
-- ---------------------------------------------------------------------
ALTER TABLE governance_audit
    ADD COLUMN hash_version SMALLINT NOT NULL DEFAULT 1,
    ADD COLUMN call_id UUID,
    ADD COLUMN end_user_id VARCHAR(120),
    ADD COLUMN risk_level VARCHAR(16),
    ADD COLUMN arguments_redacted TEXT,
    ADD COLUMN rule_id VARCHAR(120),
    ADD COLUMN policy_version BIGINT,
    ADD COLUMN approval_id UUID,
    ADD COLUMN approver VARCHAR(120),
    ADD COLUMN latency_ms BIGINT,
    ADD COLUMN detail VARCHAR(1000),
    ADD COLUMN trace_id VARCHAR(64);

ALTER TABLE governance_audit
    ALTER COLUMN decision TYPE VARCHAR(40);

CREATE INDEX idx_audit_agent ON governance_audit(agent_id);
CREATE INDEX idx_audit_tool ON governance_audit(tool_name);
CREATE INDEX idx_audit_user ON governance_audit(end_user_id);
CREATE INDEX idx_audit_call ON governance_audit(call_id);
CREATE INDEX idx_audit_approval ON governance_audit(approval_id);
CREATE INDEX idx_audit_created ON governance_audit(created_at);
