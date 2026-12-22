-- v0.5: API access for external systems (apps, credentials, key grants).

CREATE TABLE kms_app (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES app_user (id),
    name TEXT NOT NULL,
    description TEXT,
    state TEXT NOT NULL CHECK (state IN ('ACTIVE', 'SUSPENDED', 'REVOKED')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE (owner_id, name)
);
CREATE INDEX idx_kms_app_owner ON kms_app (owner_id);

CREATE TABLE kms_app_credential (
    id UUID PRIMARY KEY,
    app_id UUID NOT NULL REFERENCES kms_app (id) ON DELETE CASCADE,
    access_key_id TEXT NOT NULL UNIQUE,
    secret_hash TEXT NOT NULL,
    secret_hint TEXT NOT NULL,
    state TEXT NOT NULL CHECK (state IN ('ACTIVE', 'REVOKED')),
    last_used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ
);
CREATE INDEX idx_kms_app_credential_app ON kms_app_credential (app_id);

CREATE TABLE kms_app_grant (
    app_id UUID NOT NULL REFERENCES kms_app (id) ON DELETE CASCADE,
    key_id UUID NOT NULL REFERENCES crypto_key (id) ON DELETE CASCADE,
    permissions TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (app_id, key_id)
);
CREATE INDEX idx_kms_app_grant_key ON kms_app_grant (key_id);

GRANT SELECT, INSERT, UPDATE, DELETE ON kms_app, kms_app_credential, kms_app_grant TO keyforge_app;
