# KeyForge API smoke test

One end-to-end case: health, admin login, seeded user/auditor login, key creation,
SM4-GCM encrypt/decrypt, SM2 sign/verify, revoke rejection, audit query, destroy.

## Run

```bash
export KEYFORGE_BASE_URL=http://127.0.0.1:8080
export KEYFORGE_ADMIN_PASSWORD='...'          # current admin password
# optional
export KEYFORGE_USER_PASSWORD='Alice!Dev2026'
export KEYFORGE_AUDITOR_PASSWORD='Auditor!Dev2026'
scripts/test-api.sh
```

If the admin is in the forced-change state, also set `KEYFORGE_ADMIN_NEW_PASSWORD`.
The test creates uniquely named keys and destroys them at the end.
