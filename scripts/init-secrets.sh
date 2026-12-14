#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FILE="${KEYFORGE_MASTER_KEY_FILE:-$ROOT/secrets/master.key}"

mkdir -p "$(dirname "$FILE")"
chmod 700 "$(dirname "$FILE")"

if [[ -f "$FILE" ]]; then
  echo "master key already exists: $FILE" >&2
  exit 1
fi

openssl rand -base64 32 | tr -d '\n' > "$FILE"
chmod 600 "$FILE"
echo "generated 32-byte master key: $FILE"
