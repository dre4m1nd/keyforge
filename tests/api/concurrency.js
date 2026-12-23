import { randomUUID } from 'node:crypto';

const BASE_URL = (process.env.KEYFORGE_BASE_URL ?? 'http://127.0.0.1:8080').replace(/\/+$/, '');
const API_URL = `${BASE_URL}/api/v1`;
const ADMIN_PASSWORD = process.env.KEYFORGE_ADMIN_PASSWORD ?? '';
const LEVELS = (process.env.KEYFORGE_LEVELS ?? '1,8,32,64').split(',').map(Number).filter(Boolean);
const PER_WORKER = Number(process.env.KEYFORGE_PER_WORKER ?? 15);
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
    signal: AbortSignal.timeout(60000),
  });
  const text = await response.text();
  return { status: response.status, json: text ? JSON.parse(text) : null };
}

function percentile(values, p) {
  if (values.length === 0) return 0;
  const sorted = [...values].sort((a, b) => a - b);
  const index = Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1);
  return sorted[index];
}

async function registerUser() {
  const username = `perf-${RUN}`;
  const password = 'Perf!Dev2026';
  const response = await api('POST', '/auth/register', { body: { username, password } });
  if (response.status !== 201) {
    throw new Error(`register failed: ${response.status} ${JSON.stringify(response.json)}`);
  }
  const login = await api('POST', '/auth/login', { body: { username, password } });
  if (login.status !== 200) {
    throw new Error(`login failed: ${login.status} ${JSON.stringify(login.json)}`);
  }
  return login.json;
}

async function createKey(token, name) {
  const response = await api('POST', '/keys', {
    token,
    body: {
      name,
      type: 'SYMMETRIC',
      algorithm: 'SM4-GCM',
      purposes: ['ENCRYPT', 'DECRYPT'],
    },
  });
  if (response.status !== 201) {
    throw new Error(`create key failed: ${response.status} ${JSON.stringify(response.json)}`);
  }
  return response.json.key;
}

async function destroyKey(token, key) {
  await api('POST', `/keys/${key.id}/destroy`, {
    token,
    body: { reason: 'concurrency cleanup', confirmName: key.name },
  });
}

async function loginAdmin() {
  if (!ADMIN_PASSWORD) return null;
  const response = await api('POST', '/auth/login', { body: { username: 'admin', password: ADMIN_PASSWORD } });
  return response.status === 200 ? response.json : null;
}

async function runLevel(user, level) {
  const keys = [];
  for (let worker = 0; worker < level; worker += 1) {
    keys.push(await createKey(user.token, `perf-${RUN}-${level}-${worker}`));
  }
  const plaintext = Buffer.from('concurrency payload').toString('base64');
  const latencies = [];
  const statuses = {};
  const startedAt = process.hrtime.bigint();

  const workers = keys.map(async (key) => {
    for (let i = 0; i < PER_WORKER; i += 1) {
      const began = performance.now();
      const response = await api('POST', '/crypto/encrypt', {
        token: user.token,
        body: { keyId: key.id, plaintext },
      });
      latencies.push(performance.now() - began);
      const code = response.status === 200 ? 'OK' : response.json?.code ?? `HTTP_${response.status}`;
      statuses[code] = (statuses[code] ?? 0) + 1;
    }
  });
  await Promise.all(workers);
  const elapsedMs = Number(process.hrtime.bigint() - startedAt) / 1_000_000;
  const total = level * PER_WORKER;
  const result = {
    level,
    total,
    elapsedMs: Math.round(elapsedMs),
    throughput: Math.round((total / elapsedMs) * 1000),
    p50: Math.round(percentile(latencies, 50)),
    p95: Math.round(percentile(latencies, 95)),
    p99: Math.round(percentile(latencies, 99)),
    statuses,
  };
  await Promise.all(keys.map((key) => destroyKey(user.token, key)));
  return result;
}

async function quotaOversell(user, admin) {
  const key = await createKey(user.token, `perf-${RUN}-quota`);
  if (admin) {
    await api('PATCH', `/keys/${key.id}/quota`, {
      token: admin.token,
      body: { limit: 10, cap: 1000 },
    });
  } else {
    await api('PATCH', `/keys/${key.id}/quota`, { token: user.token, body: { limit: 10 } });
  }
  const plaintext = Buffer.from('quota payload').toString('base64');
  const attempts = 100;
  const responses = await Promise.all(
    Array.from({ length: attempts }, () =>
      api('POST', '/crypto/encrypt', { token: user.token, body: { keyId: key.id, plaintext } }),
    ),
  );
  const statuses = {};
  for (const response of responses) {
    const code = response.status === 200 ? 'OK' : response.json?.code ?? `HTTP_${response.status}`;
    statuses[code] = (statuses[code] ?? 0) + 1;
  }
  await destroyKey(user.token, key);
  return {
    limit: 10,
    attempts,
    success: statuses.OK ?? 0,
    quotaExceeded: statuses['KF-2007'] ?? 0,
    rateLimited: statuses['KF-2008'] ?? 0,
    other: Object.entries(statuses).filter(([code]) => !['OK', 'KF-2007', 'KF-2008'].includes(code)),
    oversold: (statuses.OK ?? 0) > 10,
  };
}

async function main() {
  const user = await registerUser();
  const admin = await loginAdmin();

  const levels = [];
  for (const level of LEVELS) {
    levels.push(await runLevel(user, level));
  }

  const quota = await quotaOversell(user, admin);
  const report = {
    baseUrl: BASE_URL,
    levels,
    quota,
    note:
      quota.rateLimited > 0
        ? 'rate limiting was active; restart with KEYFORGE_RATE_LIMIT_CAPACITY=100000 KEYFORGE_RATE_LIMIT_REFILL=100000 for a pure quota-oversell check'
        : 'quota check is conclusive',
  };
  console.log(JSON.stringify(report, null, 2));
  console.log('\nlevel  total  throughput/s  p50ms  p95ms  p99ms  statuses');
  for (const item of levels) {
    console.log(
      `${String(item.level).padStart(5)}  ${String(item.total).padStart(5)}  ` +
        `${String(item.throughput).padStart(12)}  ${String(item.p50).padStart(5)}  ` +
        `${String(item.p95).padStart(5)}  ${String(item.p99).padStart(5)}  ` +
        JSON.stringify(item.statuses),
    );
  }

  if (quota.oversold || quota.other.length > 0) {
    process.exitCode = 1;
  }
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
