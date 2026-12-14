#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

status=0
while IFS= read -r file; do
  node --check "$file" || status=1
done < <(find tests/api perf/k6 -name '*.js' -type f | sort)

if [[ "$status" -ne 0 ]]; then
  echo "syntax check failed" >&2
  exit 1
fi
echo "syntax OK: tests/api + perf/k6"
