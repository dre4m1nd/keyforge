import test from 'node:test';
import assert from 'node:assert/strict';
import { api, expectOk } from './lib/http.js';

test('FT-20 健康检查公开、含依赖状态且不泄露秘密', async () => {
  const response = await api('GET', '/health');
  expectOk(response, 'FT-20 health');
  const body = response.json ?? {};
  assert.ok(['UP', 'DOWN'].includes(body.status), 'health must expose status');
  assert.ok(body.checks && typeof body.checks === 'object', 'health must expose dependency checks');
  for (const dependency of ['businessDb', 'auditDb', 'redis']) {
    assert.ok(
      Object.prototype.hasOwnProperty.call(body.checks, dependency),
      `health.checks must include ${dependency}`,
    );
  }
  const serialized = JSON.stringify(body).toLowerCase();
  for (const forbidden of ['password', 'secret', 'masterkey', 'privatekey', 'jdbc:']) {
    assert.ok(!serialized.includes(forbidden), `health response must not contain ${forbidden}`);
  }
});
