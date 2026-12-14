-- v0.4: user-owned keys, algorithm allowlist, quotas, key versions, graded audit.

ALTER TABLE app_user ADD COLUMN quota_limit BIGINT NOT NULL DEFAULT 10000;
ALTER TABLE app_user ADD COLUMN quota_used BIGINT NOT NULL DEFAULT 0;
ALTER TABLE app_user ADD COLUMN banned_at TIMESTAMPTZ;
ALTER TABLE app_user ADD COLUMN ban_reason TEXT;

ALTER TABLE crypto_key ADD COLUMN quota_limit BIGINT NOT NULL DEFAULT 1000;
ALTER TABLE crypto_key ADD COLUMN quota_cap BIGINT NOT NULL DEFAULT 1000;
ALTER TABLE crypto_key ADD COLUMN quota_used BIGINT NOT NULL DEFAULT 0;

ALTER TABLE crypto_key DROP CONSTRAINT crypto_key_name_key;
ALTER TABLE crypto_key ADD CONSTRAINT uq_crypto_key_owner_name UNIQUE (owner_id, name);

CREATE TABLE key_version (
    key_id UUID NOT NULL REFERENCES crypto_key (id) ON DELETE CASCADE,
    version INTEGER NOT NULL,
    wrapped_material BYTEA,
    wrap_kek_version INTEGER,
    public_material BYTEA,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (key_id, version)
);

INSERT INTO key_version (key_id, version, wrapped_material, wrap_kek_version, public_material, created_at)
SELECT key_id, version, wrapped_material, wrap_kek_version, public_material, created_at
FROM key_material;

DROP TABLE key_material;

CREATE TABLE algorithm_policy (
    algorithm TEXT PRIMARY KEY,
    enabled BOOLEAN NOT NULL,
    reason TEXT,
    updated_by UUID,
    updated_at TIMESTAMPTZ NOT NULL
);

INSERT INTO algorithm_policy (algorithm, enabled, reason, updated_by, updated_at)
VALUES ('SM4-GCM', TRUE, NULL, NULL, now()), ('SM2', TRUE, NULL, NULL, now());

ALTER TABLE audit_event ADD COLUMN severity TEXT NOT NULL DEFAULT 'L1';
ALTER TABLE audit_event ADD COLUMN owner_id UUID;
ALTER TABLE audit_event ADD COLUMN admin_override BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_audit_event_owner ON audit_event (owner_id);
CREATE INDEX idx_audit_event_severity ON audit_event (severity);

GRANT SELECT, INSERT, UPDATE, DELETE ON key_version TO keyforge_app;
GRANT SELECT, INSERT, UPDATE ON algorithm_policy TO keyforge_app;
