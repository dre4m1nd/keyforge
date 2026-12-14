import test from 'node:test';
import assert from 'node:assert/strict';
import { api, expectOk } from './lib/http.js';
import {
  adminToken,
  createSm4Key,
  createUser,
  encrypt,
} from './lib/fixtures.js';

test('FT-17/FT-18 审计查询与链校验（AUDITOR）', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const auditor = await createUser(admin, 'AUDITOR');
  const key = await createSm4Key(admin, user);

  const encrypted = await encrypt(user.token, key.id, 'audited payload');

  const events = await api('GET', '/audit/events?action=CRYPTO_ENCRYPT&size=50', { token: auditor.token });
  expectOk(events, 'FT-17 audit query');
  assert.ok(Array.isArray(events.json?.items), 'audit query must return items[]');
  const encryptionEvents = events.json.items.filter((item) => item.action === 'CRYPTO_ENCRYPT');
  assert.ok(encryptionEvents.length >= 1, 'encryption must be audited');
  assert.ok(
    encryptionEvents.some((item) => item.resourceId === key.id && item.actorId === user.id),
    'audit event must bind actor and key id',
  );

  const maxSeq = Math.max(...events.json.items.map((item) => item.seq));
  const verified = await api('POST', '/audit/verify', {
    token: auditor.token,
    body: { fromSeq: 1, toSeq: maxSeq },
  });
  expectOk(verified, 'FT-18 audit verify');
  assert.equal(verified.json?.valid, true, 'fresh audit chain must verify');
  assert.ok(verified.json?.entriesChecked >= 1, 'verify must check at least one entry');
  assert.equal(verified.json?.firstInvalidSeq ?? null, null);

  const checkpoint = await api('GET', '/audit/checkpoint', { token: auditor.token });
  expectOk(checkpoint, 'FT-18 checkpoint');
  assert.ok(typeof checkpoint.json?.lastVerifiedSeq === 'number');
  assert.ok(encrypted.envelope);
});
