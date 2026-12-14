import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import {
  api,
  b64,
  expectCreated,
  expectNoContent,
  expectOk,
  expectStatus,
  unb64,
} from './http.js';

export const ADMIN_USERNAME = process.env.KEYFORGE_ADMIN_USERNAME ?? 'admin';
export const ADMIN_PASSWORD = process.env.KEYFORGE_ADMIN_PASSWORD ?? '';
export const ADMIN_NEW_PASSWORD = process.env.KEYFORGE_ADMIN_NEW_PASSWORD ?? '';

let adminCache;

export function unique(prefix) {
  return `${prefix}-${randomUUID().replace(/-/g, '').slice(0, 10)}`;
}

export function testPassword(prefix = 'Kf') {
  return `${prefix}!${randomUUID().replace(/-/g, '').slice(0, 12)}A9`;
}

export async function login(username, password) {
  return api('POST', '/auth/login', { body: { username, password } });
}

export async function adminToken() {
  if (adminCache) return adminCache;
  assert.ok(ADMIN_PASSWORD, 'KEYFORGE_ADMIN_PASSWORD is required to run acceptance tests');

  let response = await login(ADMIN_USERNAME, ADMIN_PASSWORD);
  if (response.status === 401 && ADMIN_NEW_PASSWORD) {
    response = await login(ADMIN_USERNAME, ADMIN_NEW_PASSWORD);
  }

  if (response.status === 403 && response.json?.code === 'KF-1003') {
    assert.ok(ADMIN_NEW_PASSWORD, 'KEYFORGE_ADMIN_NEW_PASSWORD is required for the first forced password change');
    const token = response.json?.token;
    assert.ok(token, 'login must return a token while a password change is required');
    const changed = await api('POST', '/auth/change-password', {
      token,
      body: { oldPassword: ADMIN_PASSWORD, newPassword: ADMIN_NEW_PASSWORD },
    });
    expectNoContent(changed, 'admin change-password');
    response = await login(ADMIN_USERNAME, ADMIN_NEW_PASSWORD);
  }

  expectOk(response, 'admin login');
  assert.ok(response.json?.token, 'admin login must return a token');
  adminCache = { token: response.json.token, user: response.json.user };
  return adminCache;
}

export async function createUser(admin, role) {
  const username = unique(`kf-${role.toLowerCase()}`);
  const initialPassword = testPassword('Init');
  const created = await api('POST', '/admin/users', {
    token: admin.token,
    body: { username, role, initialPassword },
  });
  expectCreated(created, `create ${role}`);
  const user = created.json?.user ?? created.json;
  assert.ok(user?.id, `create ${role} response must contain user.id`);

  let response = await login(username, initialPassword);
  expectStatus(response, 403, `${role} first login`);
  assert.equal(response.json?.code, 'KF-1003', `${role} first login must require password change`);
  assert.ok(response.json?.token, `${role} first login must return a token for change-password`);

  const newPassword = testPassword('New');
  const changed = await api('POST', '/auth/change-password', {
    token: response.json.token,
    body: { oldPassword: initialPassword, newPassword },
  });
  expectNoContent(changed, `${role} change-password`);

  response = await login(username, newPassword);
  expectOk(response, `${role} login after change`);
  assert.ok(response.json?.token, `${role} login must return a token`);

  return {
    id: user.id,
    role,
    username,
    password: newPassword,
    token: response.json.token,
  };
}

export function aclEntry(user, permissions) {
  return { principalType: 'USER', principalId: user.id, permissions };
}

export async function createKey(admin, {
  name = unique('kf-key'),
  type = 'SYMMETRIC',
  algorithm = 'SM4-GCM',
  purposes = ['ENCRYPT', 'DECRYPT'],
  quota,
  acl = [],
  token = admin.token,
} = {}) {
  const body = { name, type, algorithm, purposes, acl };
  if (quota !== undefined) body.quota = quota;
  const response = await api('POST', '/keys', { token, body });
  expectCreated(response, `create key ${name}`);
  const key = response.json?.key ?? response.json;
  assert.ok(key?.id, 'create key response must contain key.id');
  return key;
}

export async function createSm4Key(admin, user, options = {}) {
  return createKey(admin, {
    type: 'SYMMETRIC',
    algorithm: 'SM4-GCM',
    purposes: ['ENCRYPT', 'DECRYPT'],
    acl: [aclEntry(user, ['ENCRYPT', 'DECRYPT'])],
    ...options,
    quota: options.quota,
  });
}

export async function createSm2Key(admin, user, options = {}) {
  return createKey(admin, {
    type: 'ASYMMETRIC',
    algorithm: 'SM2',
    purposes: ['SIGN', 'VERIFY'],
    acl: [aclEntry(user, ['SIGN', 'VERIFY'])],
    ...options,
  });
}

export async function encrypt(token, keyId, plaintext, aad) {
  const body = { keyId, plaintext: b64(plaintext) };
  if (aad !== undefined) body.aad = b64(aad);
  const response = await api('POST', '/crypto/encrypt', { token, body });
  expectOk(response, 'encrypt');
  assert.ok(response.json?.envelope, 'encrypt response must contain envelope');
  return response.json;
}

export async function decrypt(token, envelope, aad) {
  const body = { envelope };
  if (aad !== undefined) body.aad = b64(aad);
  return api('POST', '/crypto/decrypt', { token, body });
}

export async function decryptOk(token, envelope, aad) {
  const response = await decrypt(token, envelope, aad);
  expectOk(response, 'decrypt');
  assert.ok(response.json?.plaintext !== undefined, 'decrypt response must contain plaintext');
  return { plaintext: unb64(response.json.plaintext), meta: response.json.meta };
}

export async function sign(token, keyId, message) {
  const response = await api('POST', '/crypto/sign', {
    token,
    body: { keyId, message: b64(message) },
  });
  expectOk(response, 'sign');
  assert.ok(response.json?.signature, 'sign response must contain signature');
  return response.json;
}

export async function verify(token, keyId, message, signature) {
  return api('POST', '/crypto/verify', {
    token,
    body: { keyId, message: b64(message), signature },
  });
}

export async function revoke(admin, key, reason = 'acceptance test revoke') {
  const response = await api('POST', `/keys/${key.id}/revoke`, {
    token: admin.token,
    body: { reason },
  });
  expectOk(response, 'revoke');
  return response.json;
}

export async function destroy(admin, key, reason = 'acceptance test destroy') {
  const response = await api('POST', `/keys/${key.id}/destroy`, {
    token: admin.token,
    body: { reason, confirmName: key.name },
  });
  expectOk(response, 'destroy');
  return response.json;
}
