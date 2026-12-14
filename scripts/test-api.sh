#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT/tests/api"

if [[ -z "${KEYFORGE_ADMIN_PASSWORD:-}" ]]; then
  echo "KEYFORGE_ADMIN_PASSWORD is required (see tests/api/README.md)" >&2
  exit 2
fi

exec node --test --test-concurrency=1 "$@"
