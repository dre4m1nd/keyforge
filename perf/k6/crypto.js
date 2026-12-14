import http from 'k6/http';
import { check } from 'k6';
import encoding from 'k6/encoding';

const BASE = (__ENV.KEYFORGE_BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const TOKEN = __ENV.KEYFORGE_TOKEN || '';
const KEY_ID = __ENV.KEYFORGE_KEY_ID || '';
const RATE = Number(__ENV.RATE || 300);
const DURATION = __ENV.DURATION || '120s';
const PRE_VUS = Number(__ENV.PRE_VUS || 32);
const MAX_VUS = Number(__ENV.MAX_VUS || 128);

export const options = {
  scenarios: {
    crypto: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: DURATION,
      preAllocatedVUs: PRE_VUS,
      maxVUs: MAX_VUS,
    },
  },
  thresholds: {
    'http_req_duration{op:encrypt}': ['p(95)<20'],
    'http_req_duration{op:decrypt}': ['p(95)<20'],
    'http_req_failed{op:encrypt}': ['rate<0.01'],
    'http_req_failed{op:decrypt}': ['rate<0.01'],
  },
};

export function setup() {
  if (!TOKEN || !KEY_ID) {
    throw new Error('KEYFORGE_TOKEN and KEYFORGE_KEY_ID are required; run tests/api/seed-perf.js first');
  }
  return {
    headers: {
      Authorization: `Bearer ${TOKEN}`,
      'Content-Type': 'application/json',
    },
    payload: encoding.b64encode('k'.repeat(1024)),
  };
}

export default function (data) {
  const encrypt = http.post(
    `${BASE}/api/v1/crypto/encrypt`,
    JSON.stringify({ keyId: KEY_ID, plaintext: data.payload }),
    { headers: data.headers, tags: { op: 'encrypt' } },
  );
  if (!check(encrypt, { 'encrypt 200': (r) => r.status === 200 })) {
    return;
  }

  const envelope = encrypt.json('envelope');
  if (!envelope) {
    check(encrypt, { 'envelope present': () => false });
    return;
  }

  const decrypt = http.post(
    `${BASE}/api/v1/crypto/decrypt`,
    JSON.stringify({ envelope }),
    { headers: data.headers, tags: { op: 'decrypt' } },
  );
  check(decrypt, { 'decrypt 200': (r) => r.status === 200 });
}
