import assert from 'node:assert/strict';
import test from 'node:test';
import { randomUUID } from 'node:crypto';

const BASE_URL = (process.env.KEYFORGE_BASE_URL ?? 'http://127.0.0.1:8080').replace(/\/+$/, '');
const API_URL = `${BASE_URL}/api/v1`;
const ADMIN_PASSWORD = process.env.KEYFORGE_ADMIN_PASSWORD ?? '';
const AUDITOR_PASSWORD = process.env.KEYFORGE_AUDITOR_PASSWORD ?? 'Auditor!Dev2026';
const RUN = randomUUID().slice(0, 8);
let passed = 0;

function pass(label, detail = '') {
  passed += 1;
  console.log(`PASS ${label}${detail ? ` | ${detail}` : ''}`);
}

async function api(method, path, { token, body, rawBody, headers = {} } = {}) {
  const response = await fetch(`${API_URL}${path}`, {
    method,
    headers: {
      accept: 'application/json',
      'x-request-id': randomUUID(),
      ...(body !== undefined || rawBody !== undefined ? { 'content-type': 'application/json' } : {}),
      ...(token ? { authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
    body: rawBody !== undefined ? rawBody : body === undefined ? undefined : JSON.stringify(body),
    signal: AbortSignal.timeout(20000),
  });
  const text = await response.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = { raw: text };
  }
  return { status: response.status, json, headers: response.headers };
}

function expect(response, status, code, label) {
  assert.equal(response.status, status, `${label}: ${JSON.stringify(response.json)}`);
  if (code) {
    assert.equal(response.json?.code, code, `${label}: ${JSON.stringify(response.json)}`);
  }
  return response.json;
}

async function register(username, password = 'Sec!Dev2026x') {
  expect(await api('POST', '/auth/register', { body: { username, password } }), 201, null, `register ${username}`);
  const login = await api('POST', '/auth/login', { body: { username, password } });
  return expect(login, 200, null, `login ${username}`);
}

async function createKey(token, type, name) {
  const symmetric = type === 'SYMMETRIC';
  const response = await api('POST', '/keys', {
    token,
    body: {
      name,
      type,
      algorithm: symmetric ? 'SM4-GCM' : 'SM2',
      purposes: symmetric ? ['ENCRYPT', 'DECRYPT'] : ['SIGN', 'VERIFY'],
    },
  });
  return expect(response, 201, null, `create key ${name}`).key;
}

function flipBase64Byte(value, index) {
  const bytes = Buffer.from(value, 'base64');
  bytes[index] = bytes[index] ^ 0x01;
  return bytes.toString('base64');
}

test('KeyForge security checks: authn, isolation, tamper, app access, lockout', async () => {
  assert.ok(ADMIN_PASSWORD, 'KEYFORGE_ADMIN_PASSWORD is required');
  const admin = expect(
    await api('POST', '/auth/login', { body: { username: 'admin', password: ADMIN_PASSWORD } }),
    200,
    null,
    'admin login',
  );
  const auditor = expect(
    await api('POST', '/auth/login', { body: { username: 'auditor', password: AUDITOR_PASSWORD } }),
    200,
    null,
    'auditor login',
  );

  const userA = await register(`sec-a-${RUN}`);
  const userB = await register(`sec-b-${RUN}`);
  const tokenA = userA.token;
  const tokenB = userB.token;

  // ST-01 伪造与注销令牌
  expect(await api('GET', '/keys', { token: 'not-a-real-token' }), 401, 'KF-1002', 'forged session token');
  expect(await api('POST', '/crypto/encrypt', { token: 'kf_ak_forged.secret' }), 401, 'KF-1002', 'forged app token');
  const temp = await register(`sec-logout-${RUN}`);
  expect(await api('POST', '/auth/logout', { token: temp.token }), 204, null, 'logout');
  expect(await api('GET', '/keys', { token: temp.token }), 401, 'KF-1002', 'logged-out token');
  pass('ST-01 forged token / logout invalidation');

  // ST-02 角色越权
  expect(await api('POST', '/keys', {
    token: auditor.token,
    body: { name: `sec-aud-${RUN}`, type: 'SYMMETRIC', algorithm: 'SM4-GCM', purposes: ['ENCRYPT'] },
  }), 403, 'KF-2001', 'auditor create key');
  expect(await api('GET', '/admin/users', { token: tokenA }), 403, 'KF-2001', 'user admin endpoint');
  expect(await api('GET', '/audit/events?size=5', { token: auditor.token }), 200, null, 'auditor read audit');
  pass('ST-02 role escalation rejected');

  // ST-03 跨用户资源隔离
  const keyA = await createKey(tokenA, 'SYMMETRIC', `sec-key-a-${RUN}`);
  const sm2A = await createKey(tokenA, 'ASYMMETRIC', `sec-sm2-a-${RUN}`);
  expect(await api('GET', `/keys/${keyA.id}/versions`, { token: tokenB }), 404, 'KF-2002', 'foreign key versions');
  expect(await api('POST', '/crypto/encrypt', {
    token: tokenB,
    body: { keyId: keyA.id, plaintext: Buffer.from('x').toString('base64') },
  }), 404, 'KF-2002', 'foreign key encrypt');
  expect(await api('GET', `/crypto/public-keys/${sm2A.id}`, { token: tokenB }), 404, 'KF-2002', 'foreign public key');
  const listB = expect(await api('GET', '/keys?size=200', { token: tokenB }), 200, null, 'list keys B');
  assert.ok(listB.items.every((item) => item.ownerId === userB.user.id), 'user B sees only own keys');
  pass('ST-03 cross-user isolation', '404 KF-2002');

  // ST-04 口令暴力与锁定（10 次失败）
  const lockName = `sec-lock-${RUN}`;
  expect(await api('POST', '/auth/register', { body: { username: lockName, password: 'Sec!Dev2026x' } }), 201,
    null, 'register lockout user');
  let lastFailure = null;
  for (let i = 1; i <= 10; i += 1) {
    lastFailure = await api('POST', '/auth/login', { body: { username: lockName, password: `Wrong!Pass2026-${i}` } });
    if (i < 10) {
      assert.equal(lastFailure.status, 401, `attempt ${i}: ${JSON.stringify(lastFailure.json)}`);
      assert.equal(lastFailure.json.code, 'KF-1001');
    }
  }
  assert.equal(lastFailure.status, 403, JSON.stringify(lastFailure.json));
  assert.equal(lastFailure.json.code, 'KF-1004');
  expect(await api('POST', '/auth/login', { body: { username: lockName, password: 'Sec!Dev2026x' } }),
    403, 'KF-1004', 'correct password while locked');
  pass('ST-04 login lockout after 10 failures', 'KF-1004');

  // ST-05/06 信封篡改、AAD 错配、截断
  const plaintext = Buffer.from('security payload 2026').toString('base64');
  const aad = Buffer.from('sec-aad').toString('base64');
  const envelope = expect(await api('POST', '/crypto/encrypt', {
    token: tokenA,
    body: { keyId: keyA.id, plaintext, aad },
  }), 200, null, 'encrypt').envelope;
  const envBytes = Buffer.from(envelope, 'base64');
  // 头部 43B，密文从 43 开始，tag 为末尾 16B
  const tampered = Buffer.from(envBytes);
  tampered[43] ^= 0x01;
  expect(await api('POST', '/crypto/decrypt', {
    token: tokenA,
    body: { envelope: tampered.toString('base64'), aad },
  }), 400, 'KF-3002', 'tampered ciphertext');
  expect(await api('POST', '/crypto/decrypt', {
    token: tokenA,
    body: { envelope, aad: Buffer.from('other-aad').toString('base64') },
  }), 400, 'KF-3002', 'wrong aad');
  expect(await api('POST', '/crypto/decrypt', {
    token: tokenA,
    body: { envelope: envBytes.subarray(0, envBytes.length - 1).toString('base64'), aad },
  }), 400, 'KF-3001', 'truncated envelope');
  const badMagic = Buffer.from(envBytes);
  badMagic[0] = 0x00;
  expect(await api('POST', '/crypto/decrypt', {
    token: tokenA,
    body: { envelope: badMagic.toString('base64'), aad },
  }), 400, 'KF-3001', 'bad magic');
  pass('ST-05/06 envelope tamper, AAD mismatch, truncation', 'KF-3002 / KF-3001');

  // ST-07 载荷上限与畸形输入
  const oversized = Buffer.alloc(1048577, 0x41).toString('base64');
  expect(await api('POST', '/crypto/encrypt', {
    token: tokenA,
    body: { keyId: keyA.id, plaintext: oversized },
  }), 413, 'KF-3004', 'oversized payload');
  expect(await api('POST', '/crypto/encrypt', {
    token: tokenA,
    body: { keyId: keyA.id, plaintext: '***not-base64***' },
  }), 400, 'KF-3001', 'invalid base64');
  expect(await api('POST', '/crypto/encrypt', {
    token: tokenA,
    rawBody: '{"keyId":',
  }), 400, 'KF-3001', 'malformed json');
  pass('ST-07 oversized payload / malformed input', '413 KF-3004, 400 KF-3001');

  // ST-08 SM2 公钥导出与错误签名
  const message = Buffer.from('signature message').toString('base64');
  const signed = expect(await api('POST', '/crypto/sign', {
    token: tokenA,
    body: { keyId: sm2A.id, message },
  }), 200, null, 'sign');
  const publicKey = expect(await api('GET', `/crypto/public-keys/${sm2A.id}`, { token: tokenA }), 200, null,
    'public key');
  assert.equal(publicKey.algorithm, 'SM2');
  assert.equal(publicKey.curve, 'sm2p256v1');
  assert.ok(publicKey.point.length > 0);
  const badSignature = Buffer.from(signed.signature, 'base64');
  badSignature[0] ^= 0x01;
  const verifiedBad = expect(await api('POST', '/crypto/verify', {
    token: tokenA,
    body: { keyId: sm2A.id, message, signature: badSignature.toString('base64') },
  }), 200, null, 'verify bad signature');
  assert.equal(verifiedBad.valid, false);
  const verifiedWrongMessage = expect(await api('POST', '/crypto/verify', {
    token: tokenA,
    body: { keyId: sm2A.id, message: Buffer.from('other').toString('base64'), signature: signed.signature },
  }), 200, null, 'verify wrong message');
  assert.equal(verifiedWrongMessage.valid, false);
  pass('ST-08 SM2 public key export and invalid signature', 'valid=false');

  // ST-12/13/14 接口接入：凭证、授权、暂停、吊销、跨用户
  const appName = `sec-app-${RUN}`;
  const app = expect(await api('POST', '/apps', {
    token: tokenA,
    body: { name: appName, description: 'security e2e' },
  }), 201, null, 'create app');
  const cred = expect(await api('POST', `/apps/${app.id}/credentials`, {
    token: tokenA,
    body: { note: 'primary' },
  }), 201, null, 'create credential');
  assert.ok(cred.token.startsWith('kf_'));
  assert.ok(cred.credential.secretHint.length === 4);
  const appToken = cred.token;
  const apps = expect(await api('GET', '/apps', { token: tokenA }), 200, null, 'list apps');
  const appView = apps.find((item) => item.id === app.id);
  assert.ok(appView);
  assert.equal(JSON.stringify(apps).includes(appToken), false, 'token must not be returned by list');
  assert.equal(JSON.stringify(appView).includes('secretHash'), false);
  pass('ST-12 credential secret shown once, not in list');

  expect(await api('GET', '/keys', { token: appToken }), 401, 'KF-1002', 'app token control plane');
  expect(await api('POST', '/crypto/encrypt', {
    token: appToken,
    body: { keyId: keyA.id, plaintext, aad },
  }), 404, 'KF-2002', 'app ungranted key');
  expect(await api('PUT', `/apps/${app.id}/grants/${keyA.id}`, {
    token: tokenA,
    body: { permissions: ['ENCRYPT'] },
  }), 200, null, 'grant encrypt');
  const appEnvelope = expect(await api('POST', '/crypto/encrypt', {
    token: appToken,
    body: { keyId: keyA.id, plaintext, aad },
  }), 200, null, 'app encrypt').envelope;
  expect(await api('POST', '/crypto/decrypt', {
    token: appToken,
    body: { envelope: appEnvelope, aad },
  }), 403, 'KF-2001', 'app decrypt without permission');
  expect(await api('PUT', `/apps/${app.id}/grants/${keyA.id}`, {
    token: tokenA,
    body: { permissions: ['ENCRYPT', 'DECRYPT'] },
  }), 200, null, 'grant decrypt');
  const appDecrypted = expect(await api('POST', '/crypto/decrypt', {
    token: appToken,
    body: { envelope: appEnvelope, aad },
  }), 200, null, 'app decrypt');
  assert.equal(appDecrypted.plaintext, plaintext);
  expect(await api('PUT', `/apps/${app.id}/grants/${sm2A.id}`, {
    token: tokenA,
    body: { permissions: ['SIGN', 'VERIFY'] },
  }), 200, null, 'grant sign verify');
  expect(await api('GET', `/crypto/public-keys/${sm2A.id}`, { token: appToken }), 200, null, 'app public key');
  expect(await api('PATCH', `/apps/${app.id}`, { token: tokenB, body: { name: 'hijack' } }), 404, 'KF-2002',
    'cross-user app update');
  expect(await api('DELETE', `/apps/${app.id}/credentials/${cred.credential.id}`, { token: tokenB }), 404,
    'KF-2002', 'cross-user credential revoke');
  pass('ST-13/14 app grant, permission subset, cross-user denied');

  expect(await api('DELETE', `/apps/${app.id}/credentials/${cred.credential.id}`, { token: tokenA }), 200, null,
    'revoke credential');
  expect(await api('POST', '/crypto/encrypt', {
    token: appToken,
    body: { keyId: keyA.id, plaintext, aad },
  }), 401, 'KF-1002', 'revoked credential token');
  const cred2 = expect(await api('POST', `/apps/${app.id}/credentials`, {
    token: tokenA,
    body: { note: 'second' },
  }), 201, null, 'create second credential');
  expect(await api('POST', `/apps/${app.id}/credentials`, { token: tokenA, body: { note: 'third' } }),
    201, null, 'second active credential');
  expect(await api('POST', `/apps/${app.id}/credentials`, { token: tokenA, body: { note: 'fourth' } }),
    409, 'KF-2003', 'third active credential');
  expect(await api('PATCH', `/apps/${app.id}`, { token: tokenA, body: { state: 'SUSPENDED' } }), 200, null,
    'suspend app');
  expect(await api('POST', '/crypto/encrypt', {
    token: cred2.token,
    body: { keyId: keyA.id, plaintext, aad },
  }), 401, 'KF-1002', 'suspended app token');
  expect(await api('PATCH', `/apps/${app.id}`, { token: tokenA, body: { state: 'ACTIVE' } }), 200, null,
    'resume app');
  expect(await api('POST', '/crypto/encrypt', {
    token: cred2.token,
    body: { keyId: keyA.id, plaintext, aad },
  }), 200, null, 'resumed app encrypt');
  expect(await api('DELETE', `/apps/${app.id}`, { token: tokenA }), 200, null, 'revoke app');
  expect(await api('POST', '/crypto/encrypt', {
    token: cred2.token,
    body: { keyId: keyA.id, plaintext, aad },
  }), 401, 'KF-1002', 'revoked app token');
  pass('ST-13 credential/app revoke immediate', '401 KF-1002');

  console.log(`SUMMARY ${passed} security check groups passed, run=${RUN}`);
});
