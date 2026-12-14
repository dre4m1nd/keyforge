import test from 'node:test';
import assert from 'node:assert/strict';
import { api, expectOk } from './lib/http.js';
import {
  adminToken,
  createKey,
  createSm2Key,
  createSm4Key,
  createUser,
} from './lib/fixtures.js';

test('FT-03 创建 SM4/SM2 密钥，响应不含密钥材料', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');

  const symmetric = await createSm4Key(admin, user, {
    quota: { totalOps: 1000, windowOps: 100, windowSeconds: 3600 },
  });
  assert.equal(symmetric.type, 'SYMMETRIC');
  assert.equal(symmetric.algorithm, 'SM4-GCM');
  assert.equal(symmetric.state, 'ACTIVE');
  assert.equal(symmetric.activeVersion, 1);
  assert.deepEqual(symmetric.purposes, ['ENCRYPT', 'DECRYPT']);
  assert.doesNotMatch(JSON.stringify(symmetric), /wrapped|private|secret|material/i);

  const asymmetric = await createSm2Key(admin, user);
  assert.equal(asymmetric.type, 'ASYMMETRIC');
  assert.equal(asymmetric.algorithm, 'SM2');
  assert.deepEqual(asymmetric.purposes, ['SIGN', 'VERIFY']);
  assert.doesNotMatch(JSON.stringify(asymmetric), /wrapped|private|secret|material/i);
});

test('FT-04/FT-05 密钥列表与详情按 ACL 过滤', async () => {
  const admin = await adminToken();
  const owner = await createUser(admin, 'USER');
  const outsider = await createUser(admin, 'USER');
  const auditor = await createUser(admin, 'AUDITOR');

  const visible = await createSm4Key(admin, owner);
  const hidden = await createKey(admin, { acl: [] });

  const list = await api('GET', '/keys?size=200', { token: owner.token });
  expectOk(list, 'FT-05 owner list');
  assert.ok(Array.isArray(list.json?.items), 'key list must contain items[]');
  const ids = list.json.items.map((item) => item.id);
  assert.ok(ids.includes(visible.id), 'owner must see granted key');
  assert.ok(!ids.includes(hidden.id), 'owner must not see ungranted key');

  expectOk(await api('GET', `/keys/${visible.id}`, { token: owner.token }), 'FT-05 owner detail');
  const denied = await api('GET', `/keys/${hidden.id}`, { token: outsider.token });
  assert.equal(denied.status, 404, 'outsider must get 404 for ungranted key');

  expectOk(await api('GET', `/keys/${hidden.id}`, { token: admin.token }), 'FT-05 admin detail');
  expectOk(await api('GET', `/keys/${hidden.id}`, { token: auditor.token }), 'FT-05 auditor metadata');
  assert.equal(auditor.role, 'AUDITOR');
});
