#!/usr/bin/env bash
set -euo pipefail

# Runs once inside the PostgreSQL container on first initialization.
# Passwords are injected by docker compose; no secrets are stored in this file.
: "${KEYFORGE_MIGRATOR_PASSWORD:?}"
: "${KEYFORGE_APP_PASSWORD:?}"
: "${KEYFORGE_AUDITOR_PASSWORD:?}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<SQL
CREATE ROLE keyforge_migrator LOGIN PASSWORD '${KEYFORGE_MIGRATOR_PASSWORD}';
CREATE ROLE keyforge_app LOGIN PASSWORD '${KEYFORGE_APP_PASSWORD}';
CREATE ROLE keyforge_auditor LOGIN PASSWORD '${KEYFORGE_AUDITOR_PASSWORD}';

GRANT ALL ON SCHEMA public TO keyforge_migrator;
GRANT USAGE ON SCHEMA public TO keyforge_app;
GRANT CONNECT ON DATABASE keyforge TO keyforge_app;
SQL

createdb --username "$POSTGRES_USER" --owner keyforge_migrator keyforge_audit

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname keyforge_audit <<SQL
GRANT ALL ON SCHEMA public TO keyforge_migrator;
GRANT USAGE ON SCHEMA public TO keyforge_auditor;
GRANT CONNECT ON DATABASE keyforge_audit TO keyforge_auditor;
SQL
