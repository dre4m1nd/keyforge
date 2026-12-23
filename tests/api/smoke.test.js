import assert from 'node:assert/strict';
import test from 'node:test';
import { randomUUID } from 'node:crypto';

const BASE_URL = (process.env.KEYFORGE_BASE_URL ?? 'http://127.0.0.1:8080').replace(/\/+$/, '');
const API_URL = `${BASE_URL}/api/v1`;
const ADMIN_PASSWORD = process.env.KEYFORGE_ADMIN_PASSWORD ?? '';
const ADMIN_NEW_PASSWORD = process.env.KEYFORGE_ADMIN_NEW_PASSWORD ?? '';
const RUN = randomUUID().slice(0, 8);

async function api(method, path, { token, body } = {}) {
  const response = await fetch(`${API_URL}${path}`, {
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
  return { status: response.status, json, headers: response.headers };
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
  assert.ok(newPassword, `${username} requires a password change`);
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

async function createKey(token, type) {
  const symmetric = type === 'SYMMETRIC';
  const response = await api('POST', '/keys', {
    token,
    body: {
      name: `smoke-${type.toLowerCase()}-${RUN}-${Math.random().toString(36).slice(2, 6)}`,
      type,
      algorithm: symmetric ? 'SM4-GCM' : 'SM2',
      purposes: symmetric ? ['ENCRYPT', 'DECRYPT'] : ['SIGN', 'VERIFY'],
    },
  });
  return expectStatus(response, 201, `create ${type} key`).key;
}

test('KeyForge v0.4 smoke: registration, ownership, versions, quotas, ban, algorithm switch, audit', async () => {
  assert.ok(ADMIN_PASSWORD, 'KEYFORGE_ADMIN_PASSWORD is required');

  const admin = await login('admin', ADMIN_PASSWORD, ADMIN_NEW_PASSWORD);
  const username = `smoke-${RUN}`;
  const password = 'Smoke!Dev2026';
  const registered = expectStatus(
    await api('POST', '/auth/register', { body: { username, password } }),
    201,
    'register',
  );
  assert.equal(registered.role, 'USER');
  assert.ok(registered.quotaLimit > 0);

  const duplicate = await api('POST', '/auth/register', { body: { username, password } });
  assert.equal(duplicate.status, 409);
  assert.equal(duplicate.json.code, 'KF-1005');

  const user = await login(username, password);
  const auditor = await login('auditor', process.env.KEYFORGE_AUDITOR_PASSWORD ?? 'Auditor!Dev2026');

  const algorithms = expectStatus(await api('GET', '/algorithms', { token: user.token }), 200, 'algorithms');
  assert.ok(algorithms.some((item) => item.algorithm === 'SM4-GCM' && item.enabled));

  const sm4 = await createKey(user.token, 'SYMMETRIC');
  const sm2 = await createKey(user.token, 'ASYMMETRIC');
  assert.equal(sm4.ownerId, user.user.id);
  assert.equal(sm4.quotaLimit, 1000);
  assert.equal(sm4.frozen, false);

  const plaintext = Buffer.from('user owned key').toString('base64');
  const aad = Buffer.from('archive-2026').toString('base64');
  const firstEnvelope = expectStatus(
    await api('POST', '/crypto/encrypt', {
      token: user.token,
      body: { keyId: sm4.id, plaintext, aad },
    }),
    200,
    'encrypt v1',
  ).envelope;
  const decrypted = expectStatus(
    await api('POST', '/crypto/decrypt', {
      token: user.token,
      body: { envelope: firstEnvelope, aad },
    }),
    200,
    'decrypt v1',
  );
  assert.equal(decrypted.plaintext, plaintext);

  expectStatus(await api('POST', `/keys/${sm4.id}/rotate`, { token: user.token }), 200, 'rotate');
  const versions = expectStatus(
    await api('GET', `/keys/${sm4.id}/versions`, { token: user.token }),
    200,
    'versions',
  );
  assert.deepEqual(versions.map((item) => item.version), [2, 1]);
  assert.equal(versions[0].active, true);
  const oldStillDecrypts = expectStatus(
    await api('POST', '/crypto/decrypt', {
      token: user.token,
      body: { envelope: firstEnvelope, aad },
    }),
    200,
    'decrypt v1 after rotate',
  );
  assert.equal(oldStillDecrypts.plaintext, plaintext);
  const secondEnvelope = expectStatus(
    await api('POST', '/crypto/encrypt', {
      token: user.token,
      body: { keyId: sm4.id, plaintext, aad },
    }),
    200,
    'encrypt v2',
  );
  assert.equal(secondEnvelope.meta.keyVersion, 2);
  expectStatus(
    await api('POST', `/keys/${sm4.id}/rollback`, {
      token: user.token,
      body: { version: 1, reason: 'smoke rollback' },
    }),
    200,
    'rollback',
  );
  assert.equal(
    expectStatus(
      await api('POST', '/crypto/decrypt', {
        token: user.token,
        body: { envelope: firstEnvelope, aad },
      }),
      200,
      'decrypt after rollback',
    ).plaintext,
    plaintext,
  );

  const message = Buffer.from('sign me').toString('base64');
  const signed = expectStatus(
    await api('POST', '/crypto/sign', { token: user.token, body: { keyId: sm2.id, message } }),
    200,
    'sign',
  );
  assert.equal(
    expectStatus(
      await api('POST', '/crypto/verify', {
        token: user.token,
        body: { keyId: sm2.id, message, signature: signed.signature },
      }),
      200,
      'verify',
    ).valid,
    true,
  );

  const banned = await api('POST', `/admin/users/${user.user.id}/ban`, {
    token: admin.token,
    body: { reason: 'smoke ban' },
  });
  assert.equal(banned.status, 200);
  assert.equal((await api('GET', '/keys', { token: user.token })).status, 401);
  const frozen = await api('POST', '/crypto/encrypt', {
    token: admin.token,
    body: { keyId: sm4.id, plaintext },
  });
  assert.equal(frozen.status, 403);
  assert.equal(frozen.json.code, 'KF-2010');
  expectStatus(
    await api('POST', `/admin/users/${user.user.id}/unban`, { token: admin.token }),
    200,
    'unban',
  );
  const userAgain = await login(username, password);
  expectStatus(
    await api('POST', '/crypto/encrypt', { token: userAgain.token, body: { keyId: sm4.id, plaintext, aad } }),
    200,
    'encrypt after unban',
  );

  const overrideEnvelope = expectStatus(
    await api('POST', '/crypto/encrypt', { token: admin.token, body: { keyId: sm4.id, plaintext, aad } }),
    200,
    'admin override encrypt',
  );
  assert.equal(overrideEnvelope.meta.keyId, sm4.id);

  const audit = expectStatus(
    await api('GET', '/audit/events?action=CRYPTO_ENCRYPT&size=100', { token: auditor.token }),
    200,
    'auditor events',
  );
  const overrideEvent = audit.items.find((event) => event.adminOverride && event.actorRole === 'ADMIN');
  assert.ok(overrideEvent, 'admin override event should be visible to the auditor');
  assert.equal(overrideEvent.severity, 'L3');

  const userEvents = expectStatus(
    await api('GET', '/audit/events?size=100', { token: userAgain.token }),
    200,
    'user events',
  );
  assert.ok(userEvents.items.length > 0);
  assert.ok(userEvents.items.every((event) => event.actorId === user.user.id || event.ownerId === user.user.id));
  const foreign = audit.items.find((event) => event.actorId !== user.user.id && event.ownerId !== user.user.id);
  if (foreign) {
    assert.equal((await api('GET', `/audit/events/${foreign.seq}`, { token: userAgain.token })).status, 404);
  }

  const userCryptoDenied = await api('POST', `/keys/${sm4.id}/revoke`, {
    token: auditor.token,
    body: { reason: 'auditor should not manage keys' },
  });
  assert.equal(userCryptoDenied.status, 403);
  assert.equal(userCryptoDenied.json.code, 'KF-2001');

  const quotaKey = await createKey(userAgain.token, 'SYMMETRIC');
  expectStatus(
    await api('PATCH', `/keys/${quotaKey.id}/quota`, {
      token: userAgain.token,
      body: { limit: 2 },
    }),
    200,
    'set key quota',
  );
  for (let i = 0; i < 2; i += 1) {
    expectStatus(
      await api('POST', '/crypto/encrypt', {
        token: userAgain.token,
        body: { keyId: quotaKey.id, plaintext },
      }),
      200,
      `quota call ${i}`,
    );
  }
  const exhausted = await api('POST', '/crypto/encrypt', {
    token: userAgain.token,
    body: { keyId: quotaKey.id, plaintext },
  });
  assert.equal(exhausted.status, 429);
  assert.equal(exhausted.json.code, 'KF-2007');

  const limitedKey = await createKey(userAgain.token, 'SYMMETRIC');
  let rateLimited = null;
  for (let i = 0; i < 40 && !rateLimited; i += 1) {
    const response = await api('POST', '/crypto/encrypt', {
      token: userAgain.token,
      body: { keyId: limitedKey.id, plaintext },
    });
    if (response.status === 429 && response.json.code === 'KF-2008') {
      rateLimited = response;
    }
  }
  assert.ok(rateLimited, 'rate limit should trigger');
  assert.ok(Number(rateLimited.headers.get('retry-after')) >= 1);

  const algoKey = await createKey(userAgain.token, 'SYMMETRIC');
  expectStatus(
    await api('PUT', '/admin/algorithms/SM4-GCM', {
      token: admin.token,
      body: { enabled: false, reason: 'smoke disable' },
    }),
    200,
    'disable SM4',
  );
  const disabled = await api('POST', '/crypto/encrypt', {
    token: userAgain.token,
    body: { keyId: algoKey.id, plaintext, aad },
  });
  assert.equal(disabled.status, 403);
  assert.equal(disabled.json.code, 'KF-2009');
  expectStatus(
    await api('POST', `/keys/${algoKey.id}/rotate`, { token: userAgain.token }),
    200,
    'management allowed while algorithm disabled',
  );
  expectStatus(
    await api('PUT', '/admin/algorithms/SM4-GCM', {
      token: admin.token,
      body: { enabled: true, reason: 'smoke enable' },
    }),
    200,
    'enable SM4',
  );

  const users = expectStatus(await api('GET', '/admin/users?size=200', { token: admin.token }), 200,
    'admin user list');
  assert.ok(users.items.some((item) => item.id === user.user.id && item.state === 'ACTIVE'));
  expectStatus(
    await api('PATCH', `/admin/users/${user.user.id}/quota`, {
      token: admin.token,
      body: { limit: 50 },
    }),
    200,
    'set user quota',
  );
  const staffName = `auditor-${RUN}`;
  const staffPassword = 'Auditor!Smoke1';
  expectStatus(
    await api('POST', '/admin/users', {
      token: admin.token,
      body: { username: staffName, password: staffPassword, role: 'AUDITOR' },
    }),
    201,
    'create auditor',
  );
  const staffLogin = await api('POST', '/auth/login', { body: { username: staffName, password: staffPassword } });
  assert.equal(staffLogin.status, 403);
  assert.equal(staffLogin.json.code, 'KF-1003');
  expectStatus(
    await api('POST', '/auth/change-password', {
      token: staffLogin.json.token,
      body: { oldPassword: staffPassword, newPassword: 'Auditor!Smoke2' },
    }),
    204,
    'auditor change password',
  );
  const staff = expectStatus(
    await api('POST', '/auth/login', { body: { username: staffName, password: 'Auditor!Smoke2' } }),
    200,
    'auditor login',
  );
  expectStatus(await api('GET', '/audit/events?size=5', { token: staff.token }), 200, 'new auditor audit');

  const adminBanAdmin = await api('POST', `/admin/users/${admin.user.id}/ban`, {
    token: admin.token,
    body: { reason: 'should fail' },
  });
  assert.equal(adminBanAdmin.status, 403);
  assert.equal(adminBanAdmin.json.code, 'KF-2001');

  expectStatus(
    await api('POST', `/keys/${sm4.id}/destroy`, {
      token: userAgain.token,
      body: { reason: 'smoke cleanup', confirmName: sm4.name },
    }),
    200,
    'destroy',
  );
  const destroyed = await api('POST', '/crypto/encrypt', {
    token: userAgain.token,
    body: { keyId: sm4.id, plaintext },
  });
  assert.equal(destroyed.status, 409);
  assert.equal(destroyed.json.code, 'KF-2003');

  const auditorKeyCreate = await api('POST', '/keys', {
    token: auditor.token,
    body: { name: `bad-${RUN}`, type: 'SYMMETRIC', algorithm: 'SM4-GCM', purposes: ['ENCRYPT'] },
  });
  assert.equal(auditorKeyCreate.status, 403);
  assert.equal(auditorKeyCreate.json.code, 'KF-2001');
});
