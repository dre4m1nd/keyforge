-- KeyForge append-only audit schema (keyforge_audit database)
CREATE TABLE audit_event (
    seq BIGINT PRIMARY KEY,
    ts TIMESTAMPTZ NOT NULL,
    phase TEXT NOT NULL CHECK (phase IN ('INTENT', 'RESULT', 'EVENT')),
    action TEXT NOT NULL,
    actor_id UUID,
    actor_role TEXT,
    resource_type TEXT,
    resource_id TEXT,
    outcome TEXT NOT NULL CHECK (outcome IN ('PENDING', 'SUCCESS', 'FAILED', 'DENIED')),
    error_code TEXT,
    client_ip TEXT,
    request_id TEXT,
    detail_json TEXT,
    prev_hash BYTEA NOT NULL,
    entry_hash BYTEA NOT NULL,
    mac BYTEA NOT NULL
);
CREATE INDEX idx_audit_event_ts ON audit_event (ts);
CREATE INDEX idx_audit_event_actor ON audit_event (actor_id);
CREATE INDEX idx_audit_event_action ON audit_event (action);
CREATE INDEX idx_audit_event_resource ON audit_event (resource_id);

CREATE TABLE audit_checkpoint (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    last_verified_seq BIGINT NOT NULL DEFAULT 0,
    last_verified_hash BYTEA,
    updated_at TIMESTAMPTZ
);
INSERT INTO audit_checkpoint (id, last_verified_seq) VALUES (1, 0);

GRANT USAGE ON SCHEMA public TO keyforge_auditor;
GRANT SELECT, INSERT ON audit_event TO keyforge_auditor;
GRANT SELECT, UPDATE ON audit_checkpoint TO keyforge_auditor;
