#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SCENARIO="${1:-crypto}"
shift || true

case "$SCENARIO" in
  crypto|quota|limits) ;;
  *)
    echo "usage: scripts/perf.sh [crypto|quota|limits] [k6 args...]" >&2
    exit 2
    ;;
esac

: "${KEYFORGE_TOKEN:?KEYFORGE_TOKEN is required (run tests/api/seed-perf.js)}"
: "${KEYFORGE_KEY_ID:?KEYFORGE_KEY_ID is required (run tests/api/seed-perf.js)}"

mkdir -p "$ROOT/testdata/perf"
exec k6 run \
  --out "csv=$ROOT/testdata/perf/raw-${SCENARIO}.csv" \
  --summary-export "$ROOT/testdata/perf/${SCENARIO}.json" \
  "$ROOT/perf/k6/${SCENARIO}.js" "$@"
