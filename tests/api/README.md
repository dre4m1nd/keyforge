# KeyForge API Acceptance Tests (TDD, red first)

Black-box tests for the REST contract in `docs/02`. They use only Node >= 24 built-ins (`fetch`, `node:test`, `node:assert`), so no `npm install` is required.

## Run

```bash
export KEYFORGE_BASE_URL=http://127.0.0.1:8080
export KEYFORGE_ADMIN_PASSWORD='...'          # current admin password
export KEYFORGE_ADMIN_NEW_PASSWORD='...'      # only for the first forced password change
scripts/test-api.sh
```

The suite creates uniquely named USER/AUDITOR accounts and keys, drives the forced password-change flow, and leaves audit records intact. It triggers account lockout and rate limits on purpose; use a test instance only.

## Status

**Red by design.** The backend is not implemented yet, so all tests fail at connection/assertion time. Do not weaken assertions to make them pass; implement the contract in `docs/02` instead.

## Files

| File | Cases |
| --- | --- |
| `auth.test.js` | FT-01, FT-02, FT-19, ST-01～ST-04 |
| `keys.test.js` | FT-03, FT-04, FT-05 |
| `crypto.test.js` | FT-06～FT-14, ST-05, ST-06, ST-08, ST-10 |
| `audit.test.js` | FT-17, FT-18 |
| `health.test.js` | FT-20 |
| `seed-perf.js` | creates a USER + SM4 key and prints perf env JSON |

Cases requiring direct DB/Redis fault injection (ST-12～ST-21) live in JUnit + Testcontainers in W2; see `docs/07` 7.5.

## Conventions

- Test names start with the case ID from `docs/04`.
- Assertions check HTTP status, `problem+json.code` and key fields; “not 200” alone is not enough.
- Every test is self-contained; no ordering dependency.
- A failure message includes the request path and response fragment; use `X-Request-Id` / `requestId` to correlate with logs.
