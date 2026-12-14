import assert from 'node:assert/strict';
import test from 'node:test';
import { randomUUID } from 'node:crypto';

const BASE_URL = (process.env.KEYFORGE_BASE_URL ?? 'http://127.0.0.1:8080').replace(/\/+$/, '');
const ADMIN_PASSWORD = process.env.KEYFORGE_ADMIN_PASSWORD ?? '';
const ADMIN_NEW_PASSWORD = process.env.KEYFORGE_ADMIN_NEW_PASSWORD ?? '';
const USER_NAME = process.env.KEYFORGE_USER ?? 'alice';
const USER_PASSWORD = process.env.KEYFORGE_USER_PASSWORD ?? 'Alice!Dev2026';
const AUDITOR_NAME = process.env.KEYFORGE_AUDITOR ?? 'auditor';
const AUDITOR_PASSWORD = process.env.KEYFORGE_AUDITOR_PASSWORD ?? 'Auditor!Dev2026';

async function api(method, path, { token, body } = {}) {
  const response = await fetch(`${BASE_URL}${path}`, {
    method,
    headers: {
      accept: 'application/json',
      'x-request-id': randomUUID(),
      ...(body !== undefined ? { 'content-type': 'application/json' } : {}),
      ...(token ? { authorization: `Bearer ${token}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: AbortSignal.timeout(20000),
  });
  const text = await response.text();
  const json = text ? JSON.parse(text) : null;
  return { status: response.status, json };
}

function expectStatus(response, status, label) {
  assert.equal(response.status, status, `${label}: ${JSON.stringify(response.json)}`);
  return response.json;
}

async function login(username, password, newPassword) {
  const first = await api('POST', '/auth/login', { body: { username, password } });
  if (first.status === 200) {
    return first.json;
  }
  assert.equal(first.status, 403, `login ${username}: ${JSON.stringify(first.json)}`);
  assert.equal(first.json.code, 'KF-1003');
  assert.ok(newPassword, `${username} requires a password change; set the *_NEW_PASSWORD env`);
  expectStatus(
    await api('POST', '/auth/change-password', {
      token: first.json.token,
      body: { oldPassword: password, newPassword },
    }),
    204,
    'change password',
  );
  return expectStatus(
    await api('POST', '/auth/login', { body: { username, password: newPassword } }),
    200,
    'login after change',
  );
}

test('KeyForge smoke: health, login, key lifecycle, crypto, audit', async () => {
  assert.ok(ADMIN_PASSWORD, 'KEYFORGE_ADMIN_PASSWORD is required');

  const health = expectStatus(await api('GET', '/health'), 200, 'health');
  assert.equal(health.status, 'UP');

  const admin = await login('admin', ADMIN_PASSWORD, ADMIN_NEW_PASSWORD);
  const user = await login(USER_NAME, USER_PASSWORD);
  const auditor = await login(AUDITOR_NAME, AUDITOR_PASSWORD);

  const suffix = Date.now().toString(36);
  const symmetricName = `smoke-sm4-${suffix}`;
  const asymmetricName = `smoke-sm2-${suffix}`;

  const sm4 = expectStatus(
    await api('POST', '/keys', {
      token: admin.token,
      body: {
        name: symmetricName,
        type: 'SYMMETRIC',
        algorithm: 'SM4-GCM',
        purposes: ['ENCRYPT', 'DECRYPT'],
      },
    }),
    201,
    'create sm4 key',
  ).key;
  const sm2 = expectStatus(
    await api('POST', '/keys', {
      token: admin.token,
      body: {
        name: asymmetricName,
        type: 'ASYMMETRIC',
        algorithm: 'SM2',
        purposes: ['SIGN', 'VERIFY'],
      },
    }),
    201,
    'create sm2 key',
  ).key;

  const visible = expectStatus(
    await api('GET', '/keys?size=200', { token: user.token }),
    200,
    'user key list',
  );
  assert.ok(visible.items.some((key) => key.id === sm4.id), 'user should see the new key');

  const plaintext = Buffer.from('密钥 smoke 测试').toString('base64');
  const aad = Buffer.from('archive-2026').toString('base64');
  const encrypted = expectStatus(
    await api('POST', '/crypto/encrypt', {
      token: user.token,
      body: { keyId: sm4.id, plaintext, aad },
    }),
    200,
    'encrypt',
  );
  const decrypted = expectStatus(
    await api('POST', '/crypto/decrypt', {
      token: user.token,
      body: { envelope: encrypted.envelope, aad },
    }),
    200,
    'decrypt',
  );
  assert.equal(decrypted.plaintext, plaintext);

  const message = Buffer.from('sign me').toString('base64');
  const signed = expectStatus(
    await api('POST', '/crypto/sign', {
      token: user.token,
      body: { keyId: sm2.id, message },
    }),
    200,
    'sign',
  );
  const verified = expectStatus(
    await api('POST', '/crypto/verify', {
      token: user.token,
      body: { keyId: sm2.id, message, signature: signed.signature },
    }),
    200,
    'verify',
  );
  assert.equal(verified.valid, true);
  const tampered = expectStatus(
    await api('POST', '/crypto/verify', {
      token: user.token,
      body: { keyId: sm2.id, message: Buffer.from('sign me!').toString('base64'), signature: signed.signature },
    }),
    200,
    'verify tampered',
  );
  assert.equal(tampered.valid, false);

  expectStatus(
    await api('POST', `/keys/${sm4.id}/revoke`, {
      token: admin.token,
      body: { reason: 'smoke revoke' },
    }),
    200,
    'revoke',
  );
  const rejected = await api('POST', '/crypto/encrypt', {
    token: user.token,
    body: { keyId: sm4.id, plaintext },
  });
  assert.equal(rejected.status, 409);
  assert.equal(rejected.json.code, 'KF-2003');

  const audit = expectStatus(
    await api('GET', '/audit/events?action=KEY_CREATE&size=50', { token: auditor.token }),
    200,
    'audit list',
  );
  assert.ok(audit.items.some((event) => event.resourceId === sm4.id));
  const first = audit.items[0];
  const detail = expectStatus(
    await api('GET', `/audit/events/${first.seq}`, { token: auditor.token }),
    200,
    'audit detail',
  );
  assert.equal(detail.seq, first.seq);

  const forbidden = await api('GET', '/audit/events', { token: user.token });
  assert.equal(forbidden.status, 403);
  assert.equal(forbidden.json.code, 'KF-2001');

  expectStatus(
    await api('POST', `/keys/${sm4.id}/destroy`, {
      token: admin.token,
      body: { reason: 'smoke cleanup', confirmName: symmetricName },
    }),
    200,
    'destroy sm4',
  );
  expectStatus(
    await api('POST', `/keys/${sm2.id}/destroy`, {
      token: admin.token,
      body: { reason: 'smoke cleanup', confirmName: asymmetricName },
    }),
    200,
    'destroy sm2',
  );
});
