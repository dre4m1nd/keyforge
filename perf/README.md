# k6 performance suite

k6 **1.8.3**, Docker image `grafana/k6:1.8.3` or local binary. These scripts are data collectors for `docs/04` PT cases; they are not correctness tests.

## Prepare

Start KeyForge and a test user/key:

```bash
node tests/api/seed-perf.js > /tmp/keyforge-perf.json
export KEYFORGE_TOKEN="$(jq -r .token /tmp/keyforge-perf.json)"
export KEYFORGE_KEY_ID="$(jq -r .keyId /tmp/keyforge-perf.json)"
export KEYFORGE_BASE_URL=http://127.0.0.1:8080
```

The seeded key has a high quota (10M total / 1M per hour) so quota does not mask latency.

## Run

```bash
# PT-02/PT-03: 1 KiB encrypt+decrypt, 300 rps, 2 min, 5 repetitions externally
k6 run --out csv=testdata/perf/raw-crypto.csv --summary-export=testdata/perf/crypto.json perf/k6/crypto.js

# PT-09: exactly 640 encrypt attempts at 64 VUs against a fresh key with quota=20
node tests/api/seed-perf-quota.js > /tmp/keyforge-quota.json
export KEYFORGE_TOKEN="$(jq -r .token /tmp/keyforge-quota.json)"
export KEYFORGE_KEY_ID="$(jq -r .keyId /tmp/keyforge-quota.json)"
QUOTA=20 k6 run perf/k6/quota.js

# ST-11: burst traffic, observe 429 share and zero 5xx
k6 run --out csv=testdata/perf/raw-limits.csv perf/k6/limits.js
```

`crypto.js` tags requests with `op=encrypt|decrypt`; thresholds are p95 < 20 ms. Override `RATE`, `DURATION`, `PRE_VUS`, `MAX_VUS` via env. Run 5 times, keep every raw CSV, and report median + min/max per `docs/04` 4.5.1.

## Notes

- Do not run against production or non-loopback hosts.
- k6 and the target on the same host contend for CPU; record `client_cpu_pct` and `lscpu`.
- `quota.js` requires a fresh key with `totalOps=20`; create it with `tests/api/seed-perf-quota.js` (or reuse `seed-perf.js` and patch quota).
- The `limits.js` 429 share depends on `KEYFORGE_RATE_LIMIT_RPS/BURST`; record the config in `env.txt`.
