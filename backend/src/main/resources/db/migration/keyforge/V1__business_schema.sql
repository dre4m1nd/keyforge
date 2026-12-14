-- KeyForge business schema (keyforge database)
CREATE TABLE app_user (
    id UUID PRIMARY KEY,
    username TEXT NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    role TEXT NOT NULL CHECK (role IN ('ADMIN', 'USER', 'AUDITOR')),
    state TEXT NOT NULL CHECK (state IN ('ACTIVE', 'LOCKED', 'DISABLED')),
    must_change_password BOOLEAN NOT NULL DEFAULT TRUE,
    failed_attempts INTEGER NOT NULL DEFAULT 0 CHECK (failed_attempts >= 0),
    locked_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE crypto_key (
    id UUID PRIMARY KEY,
    name TEXT NOT NULL UNIQUE,
    type TEXT NOT NULL CHECK (type IN ('SYMMETRIC', 'ASYMMETRIC')),
    algorithm TEXT NOT NULL,
    purposes TEXT NOT NULL,
    state TEXT NOT NULL CHECK (state IN ('ACTIVE', 'REVOKED', 'DESTROYED')),
    owner_id UUID NOT NULL REFERENCES app_user (id),
    active_version INTEGER NOT NULL CHECK (active_version >= 1),
    row_version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_crypto_key_state ON crypto_key (state);
CREATE INDEX idx_crypto_key_owner ON crypto_key (owner_id);

CREATE TABLE key_version (
    key_id UUID NOT NULL REFERENCES crypto_key (id) ON DELETE CASCADE,
    version INTEGER NOT NULL CHECK (version >= 1),
    state TEXT NOT NULL CHECK (state IN ('ACTIVE', 'DEPRECATED', 'RETIRED', 'DESTROYED')),
    wrapped_material BYTEA,
    wrap_nonce BYTEA,
    wrap_alg TEXT,
    wrap_kek_version INTEGER,
    public_material BYTEA,
    created_at TIMESTAMPTZ NOT NULL,
    activated_at TIMESTAMPTZ,
    PRIMARY KEY (key_id, version)
);

CREATE TABLE key_acl (
    key_id UUID NOT NULL REFERENCES crypto_key (id) ON DELETE CASCADE,
    principal_type TEXT NOT NULL CHECK (principal_type IN ('USER')),
    principal_id UUID NOT NULL,
    permissions TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (key_id, principal_type, principal_id)
);
CREATE INDEX idx_key_acl_principal ON key_acl (principal_id);

CREATE TABLE key_quota (
    key_id UUID PRIMARY KEY REFERENCES crypto_key (id) ON DELETE CASCADE,
    total_limit BIGINT CHECK (total_limit IS NULL OR total_limit >= 0),
    window_limit BIGINT CHECK (window_limit IS NULL OR window_limit >= 0),
    window_seconds INTEGER CHECK (window_seconds IS NULL OR window_seconds >= 1),
    used_total BIGINT NOT NULL DEFAULT 0 CHECK (used_total >= 0),
    used_window BIGINT NOT NULL DEFAULT 0 CHECK (used_window >= 0),
    window_start TIMESTAMPTZ NOT NULL DEFAULT now(),
    row_version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE kek (
    version INTEGER PRIMARY KEY,
    wrapped_key BYTEA NOT NULL,
    wrap_nonce BYTEA,
    state TEXT NOT NULL CHECK (state IN ('ACTIVE', 'RETIRED')),
    created_at TIMESTAMPTZ NOT NULL,
    retired_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX uq_kek_single_active ON kek (state) WHERE state = 'ACTIVE';

CREATE TABLE audit_outbox (
    id UUID PRIMARY KEY,
    event_json TEXT NOT NULL,
    state TEXT NOT NULL CHECK (state IN ('PENDING', 'DONE', 'DEAD')),
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_audit_outbox_state ON audit_outbox (state, next_attempt_at);

GRANT USAGE ON SCHEMA public TO keyforge_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO keyforge_app;
