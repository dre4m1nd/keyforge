import test from 'node:test';
import assert from 'node:assert/strict';
import { api, expectOk, expectProblem, expectStatus, unb64 } from './lib/http.js';
import {
  adminToken,
  createKey,
  createSm2Key,
  createSm4Key,
  createUser,
  decrypt,
  decryptOk,
  destroy,
  encrypt,
  revoke,
  sign,
  verify,
} from './lib/fixtures.js';

function envelopeBuffer(json) {
  return Buffer.from(json.envelope, 'base64');
}

function mutate(buffer, offset, value) {
  const copy = Buffer.from(buffer);
  copy[offset] = value;
  return copy.toString('base64');
}

function expectRejected(response, codes, context) {
  assert.ok(
    [400, 404].includes(response.status),
    `${context} expected 400/404, got ${response.status}: ${response.text?.slice(0, 200)}`,
  );
  assert.ok(codes.includes(response.json?.code), `${context} expected ${codes.join('/')}, got ${response.json?.code}`);
}

test('FT-06 加解密回环：空串、文本、64 KiB 与 AAD 绑定', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const key = await createSm4Key(admin, user);

  for (const payload of [Buffer.alloc(0), Buffer.from('hello keyforge'), Buffer.alloc(64 * 1024, 0x61)]) {
    const encrypted = await encrypt(user.token, key.id, payload);
    assert.equal(encrypted.meta.keyVersion, 1);
    const decrypted = await decryptOk(user.token, encrypted.envelope);
    assert.deepEqual(decrypted.plaintext, payload);
    assert.equal(decrypted.meta.keyVersion, 1);
  }

  const withAad = await encrypt(user.token, key.id, 'bound', 'archive-1');
  const good = await decrypt(user.token, withAad.envelope, 'archive-1');
  expectOk(good, 'FT-06 decrypt with AAD');
  assert.deepEqual(unb64(good.json.plaintext), Buffer.from('bound'));

  const wrongAad = await decrypt(user.token, withAad.envelope, 'archive-2');
  expectProblem(wrongAad, 400, 'KF-3002', 'FT-06 wrong AAD');

  const missingAad = await decrypt(user.token, withAad.envelope);
  expectProblem(missingAad, 400, 'KF-3002', 'FT-06 missing AAD');
});

test('FT-07/FT-10 轮换后新加密用新版本，旧信封仍可解', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const key = await createSm4Key(admin, user);

  const before = await encrypt(user.token, key.id, 'before rotation');
  assert.equal(before.meta.keyVersion, 1);

  const rotated = await api('POST', `/keys/${key.id}/rotate`, {
    token: admin.token,
    body: { reason: 'acceptance rotation' },
  });
  expectOk(rotated, 'FT-10 rotate');

  const after = await encrypt(user.token, key.id, 'after rotation');
  assert.equal(after.meta.keyVersion, 2, 'new encryption must use new version');

  const oldPlain = await decryptOk(user.token, before.envelope);
  assert.deepEqual(oldPlain.plaintext, Buffer.from('before rotation'));
  assert.equal(oldPlain.meta.keyVersion, 1);
});

test('FT-11 版本回溯：激活 v1 后加密用 v1，v2 信封仍可解', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const key = await createSm4Key(admin, user);

  await api('POST', `/keys/${key.id}/rotate`, { token: admin.token, body: { reason: 'to v2' } });
  const v2 = await encrypt(user.token, key.id, 'v2 data');
  assert.equal(v2.meta.keyVersion, 2);

  const activated = await api('POST', `/keys/${key.id}/versions/1/activate`, {
    token: admin.token,
    body: { reason: 'rollback for acceptance test' },
  });
  expectOk(activated, 'FT-11 activate v1');

  const v1 = await encrypt(user.token, key.id, 'v1 data');
  assert.equal(v1.meta.keyVersion, 1, 'encryption must use activated version');

  const stillV2 = await decryptOk(user.token, v2.envelope);
  assert.deepEqual(stillV2.plaintext, Buffer.from('v2 data'));
  assert.equal(stillV2.meta.keyVersion, 2);
});

test('FT-12/FT-13 吊销拒绝全部运算，销毁后材料不可用', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const key = await createSm4Key(admin, user);
  const envelope = await encrypt(user.token, key.id, 'to revoke');

  await revoke(admin, key);
  expectProblem(
    await api('POST', '/crypto/encrypt', {
      token: user.token,
      body: { keyId: key.id, plaintext: 'aGVsbG8=' },
    }),
    409,
    'KF-2003',
    'FT-12 encrypt after revoke',
  );
  expectProblem(await decrypt(user.token, envelope.envelope), 409, 'KF-2003', 'FT-12 decrypt after revoke');

  await destroy(admin, key);
  expectProblem(
    await api('POST', '/crypto/encrypt', {
      token: user.token,
      body: { keyId: key.id, plaintext: 'aGVsbG8=' },
    }),
    409,
    'KF-2003',
    'FT-13 encrypt after destroy',
  );

  const detail = await api('GET', `/keys/${key.id}`, { token: admin.token });
  expectOk(detail, 'FT-13 key metadata after destroy');
  assert.equal(detail.json?.key?.state ?? detail.json?.state, 'DESTROYED');
});

test('FT-14/ST-10 配额耗尽与 64 并发不超卖', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');

  const small = await createSm4Key(admin, user, { quota: { totalOps: 2 } });
  await encrypt(user.token, small.id, 'one');
  await encrypt(user.token, small.id, 'two');
  expectProblem(
    await api('POST', '/crypto/encrypt', {
      token: user.token,
      body: { keyId: small.id, plaintext: 'dGhyZWU=' },
    }),
    403,
    'KF-2004',
    'FT-14 quota exhausted',
  );

  const quota = 20;
  const concurrent = await createSm4Key(admin, user, { quota: { totalOps: quota } });
  const requests = Array.from({ length: 64 }, () =>
    api('POST', '/crypto/encrypt', {
      token: user.token,
      body: { keyId: concurrent.id, plaintext: 'Y29uY3VycmVudA==' },
    }),
  );
  const responses = await Promise.all(requests);
  const successes = responses.filter((response) => response.status === 200);
  const quotaDenied = responses.filter((response) => response.status === 403 && response.json?.code === 'KF-2004');
  const serverErrors = responses.filter((response) => response.status >= 500);

  assert.equal(successes.length, quota, 'success count must equal quota exactly');
  assert.equal(quotaDenied.length, 64 - quota, 'all other requests must be quota-denied');
  assert.equal(serverErrors.length, 0, 'concurrent quota must not produce 5xx');
});

test('FT-08 SM2 签名/验签与错误签名 false', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const key = await createSm2Key(admin, user);
  const message = Buffer.from('signed document');

  const signed = await sign(user.token, key.id, message);
  assert.equal(signed.meta.alg, 'SM2-SM3');
  assert.ok(signed.signature);

  const good = await verify(user.token, key.id, message, signed.signature);
  expectOk(good, 'FT-08 verify');
  assert.equal(good.json?.valid, true);

  const modified = await verify(user.token, key.id, Buffer.from('signed document!'), signed.signature);
  expectOk(modified, 'FT-08 verify modified');
  assert.equal(modified.json?.valid, false);

  const signatureBytes = Buffer.from(signed.signature, 'base64');
  signatureBytes[signatureBytes.length - 1] ^= 0x01;
  const tampered = await verify(user.token, key.id, message, signatureBytes.toString('base64'));
  expectOk(tampered, 'FT-08 verify tampered signature');
  assert.equal(tampered.json?.valid, false);
});

test('FT-09 导出 SM2 公钥格式', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const key = await createSm2Key(admin, user);

  const response = await api('GET', `/crypto/public-keys/${key.id}`, { token: user.token });
  expectOk(response, 'FT-09 public key');
  const point = Buffer.from(response.json?.point ?? '', 'base64');
  assert.equal(point.length, 65, 'SM2 uncompressed public point must be 65 bytes');
  assert.equal(point[0], 0x04);
  assert.equal(response.json?.curve, 'sm2p256v1');
  assert.equal(response.json?.userId, '1234567812345678');
});

test('ST-05/ST-06 信封逐字段篡改、截断、追加与拼接均拒绝', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const keyA = await createSm4Key(admin, user);
  const keyB = await createSm4Key(admin, user);

  const encrypted = await encrypt(user.token, keyA.id, 'tamper target');
  const buffer = envelopeBuffer(encrypted);
  assert.equal(buffer.subarray(0, 4).toString('ascii'), 'KFEN');

  const cases = [
    ['magic', mutate(buffer, 0, 0x00), ['KF-3001']],
    ['formatVersion', mutate(buffer, 4, 0x09), ['KF-3003']],
    ['algId', mutate(buffer, 5, 0x09), ['KF-3003']],
    ['purpose', mutate(buffer, 26, 0x09), ['KF-3003']],
    ['nonce', mutate(buffer, 27, buffer[27] ^ 0xff), ['KF-3002']],
    ['ciphertext', mutate(buffer, 43, buffer[43] ^ 0xff), ['KF-3002']],
    ['tag', mutate(buffer, buffer.length - 1, buffer[buffer.length - 1] ^ 0xff), ['KF-3002']],
    ['truncated', buffer.subarray(0, buffer.length - 1).toString('base64'), ['KF-3001']],
    ['appended', Buffer.concat([buffer, Buffer.from([0x00])]).toString('base64'), ['KF-3001']],
  ];

  for (const [label, envelope, codes] of cases) {
    const response = await decrypt(user.token, envelope);
    expectRejected(response, codes, `ST-05 ${label}`);
  }

  const nullLength = Buffer.from(buffer);
  nullLength.writeUInt32BE(0, 39);
  expectRejected(await decrypt(user.token, nullLength.toString('base64')), ['KF-3001'], 'ST-05 ctLen=0');

  const foreign = envelopeBuffer(await encrypt(user.token, keyB.id, 'other key'));
  const spliced = Buffer.from(buffer);
  foreign.copy(spliced, 6, 6, 26);
  expectRejected(await decrypt(user.token, spliced.toString('base64')), ['KF-3002'], 'ST-06 header splice');

  const missingKey = Buffer.from(buffer);
  missingKey[6] ^= 0xff;
  expectRejected(await decrypt(user.token, missingKey.toString('base64')), ['KF-2002', 'KF-3002'], 'ST-05 keyId');

  const missingVersion = Buffer.from(buffer);
  missingVersion.writeUInt32BE(0xff, 22);
  expectRejected(await decrypt(user.token, missingVersion.toString('base64')), ['KF-2006', 'KF-3002'], 'ST-05 keyVersion');

  expectRejected(await decrypt(user.token, '!!!not-base64!!!'), ['KF-3001'], 'ST-07 invalid base64');
});

test('ST-08 用另一把密钥的信封头解原密文必须失败', async () => {
  const admin = await adminToken();
  const user = await createUser(admin, 'USER');
  const keyA = await createSm4Key(admin, user);
  const keyB = await createSm4Key(admin, user);

  const envelopeA = envelopeBuffer(await encrypt(user.token, keyA.id, 'secret A'));
  const envelopeB = envelopeBuffer(await encrypt(user.token, keyB.id, 'secret B'));

  const swapped = Buffer.from(envelopeA);
  envelopeB.copy(swapped, 6, 6, 26);
  expectRejected(await decrypt(user.token, swapped.toString('base64')), ['KF-3002'], 'ST-08 wrong key');
});
