import test from 'node:test';
import assert from 'node:assert/strict';
import { api, expectNoContent, expectOk, expectProblem, expectStatus } from './lib/http.js';
import {
  adminToken,
  createKey,
  createUser,
  login,
  testPassword,
  unique,
} from './lib/fixtures.js';

test('FT-01 登录成功、错误口令与未知用户统一 401', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');

  const ok = await login(user.username, user.password);
  expectOk(ok, 'FT-01 login');
  assert.ok(ok.json?.token, 'login must return a token');

  const bad = await login(user.username, 'Wrong!Password9');
  expectProblem(bad, 401, 'KF-1001', 'FT-01 wrong password');

  const unknown = await login(unique('no-such-user'), 'Wrong!Password9');
  expectProblem(unknown, 401, 'KF-1001', 'FT-01 unknown user');
  assert.equal(bad.json?.detail, unknown.json?.detail, 'unknown user and wrong password should use the same detail');
});

test('FT-02 首次登录强制改密，改密前其他接口 403', async () => {
  const admin = await adminToken();
  const username = unique('kf-force');
  const initialPassword = testPassword('Init');
  const created = await api('POST', '/admin/users', {
    token: admin.token,
    body: { username, role: 'USER', initialPassword },
  });
  expectStatus(created, 201, 'FT-02 create user');

  const first = await login(username, initialPassword);
  expectProblem(first, 403, 'KF-1003', 'FT-02 first login');
  assert.ok(first.json?.token, 'forced-change login must return a token');

  const blocked = await api('GET', '/auth/me', { token: first.json.token });
  expectProblem(blocked, 403, 'KF-1003', 'FT-02 other endpoint before change');

  const newPassword = testPassword('New');
  const changed = await api('POST', '/auth/change-password', {
    token: first.json.token,
    body: { oldPassword: initialPassword, newPassword },
  });
  expectNoContent(changed, 'FT-02 change-password');

  const after = await login(username, newPassword);
  expectOk(after, 'FT-02 login after change');
  assert.ok(after.json?.token);
});

test('ST-01 伪造令牌、改密后旧令牌与踢出语义', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');

  const forged = await api('GET', '/auth/me', { token: 'not-a-valid-token' });
  expectProblem(forged, 401, 'KF-1002', 'ST-01 forged token');

  const newPassword = testPassword('New');
  const changed = await api('POST', '/auth/change-password', {
    token: user.token,
    body: { oldPassword: user.password, newPassword },
  });
  expectNoContent(changed, 'ST-01 change-password');

  const oldToken = await api('GET', '/auth/me', { token: user.token });
  expectProblem(oldToken, 401, 'KF-1002', 'ST-01 old token after password change');

  const relogin = await login(user.username, newPassword);
  expectOk(relogin, 'ST-01 relogin');
  assert.ok(relogin.json?.token);
});

test('ST-02 角色越权：USER 管理、ADMIN/AUDITOR 运算均拒绝', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const auditor = await createUser(admin, 'AUDITOR');

  const key = await createKey(admin, {
    acl: [{ principalType: 'USER', principalId: user.id, permissions: ['ENCRYPT'] }],
  });
  const encryptBody = { keyId: key.id, plaintext: 'aGVsbG8=' };

  const userAdmin = await api('GET', '/admin/users', { token: user.token });
  expectProblem(userAdmin, 403, 'KF-2001', 'ST-02 USER -> /admin');

  const adminCrypto = await api('POST', '/crypto/encrypt', { token: admin.token, body: encryptBody });
  expectProblem(adminCrypto, 403, 'KF-2001', 'ST-02 ADMIN -> /crypto');

  const auditorCrypto = await api('POST', '/crypto/encrypt', { token: auditor.token, body: encryptBody });
  expectProblem(auditorCrypto, 403, 'KF-2001', 'ST-02 AUDITOR -> /crypto');

  const auditorAudit = await api('GET', '/audit/events?size=1', { token: auditor.token });
  expectOk(auditorAudit, 'ST-02 AUDITOR -> /audit');
});

test('ST-03 资源枚举：未授权与不存在统一 404', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const key = await createKey(admin, { acl: [] });

  const unauthorized = await api('GET', `/keys/${key.id}`, { token: user.token });
  expectProblem(unauthorized, 404, 'KF-2002', 'ST-03 existing but unauthorized');

  const missing = await api('GET', `/keys/${crypto.randomUUID()}`, { token: user.token });
  expectProblem(missing, 404, 'KF-2002', 'ST-03 missing');
  assert.equal(unauthorized.json?.detail, missing.json?.detail, 'response detail must not reveal existence');
});

test('ST-04 口令暴力触发限速/锁定，正确口令不得绕过', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');

  const codes = [];
  for (let index = 0; index < 11; index += 1) {
    const response = await login(user.username, `Wrong!${index}Password9`);
    codes.push(response.json?.code ?? `HTTP-${response.status}`);
  }
  assert.ok(
    codes.every((code) => ['KF-1001', 'KF-1004', 'KF-2005'].includes(code)),
    `expected only auth failures/429, got ${codes.join(',')}`,
  );
  assert.ok(codes.some((code) => code === 'KF-1004' || code === 'KF-2005'), 'brute force must trigger lockout or rate limit');

  const correct = await login(user.username, user.password);
  assert.notEqual(correct.status, 200, 'correct password must not bypass lockout/rate limit');
  assert.ok(['KF-1004', 'KF-2005'].includes(correct.json?.code), `expected KF-1004/KF-2005, got ${correct.json?.code}`);
});

test('FT-19 管理员改角色后旧会话立即失效，新会话按新角色授权', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');

  const changed = await api('PATCH', `/admin/users/${user.id}`, {
    token: admin.token,
    body: { role: 'AUDITOR' },
  });
  expectStatus(changed, 200, 'FT-19 change role');

  const oldSession = await api('GET', '/auth/me', { token: user.token });
  expectProblem(oldSession, 401, 'KF-1002', 'FT-19 old token after role change');

  const relogin = await login(user.username, user.password);
  expectOk(relogin, 'FT-19 relogin as AUDITOR');
  const audit = await api('GET', '/audit/events?size=1', { token: relogin.json.token });
  expectOk(audit, 'FT-19 new role can read audit');
});
