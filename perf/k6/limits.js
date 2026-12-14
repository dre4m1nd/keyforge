import http from 'k6/http';
import { Counter } from 'k6/metrics';
import { check } from 'k6';

const BASE = (__ENV.KEYFORGE_BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const TOKEN = __ENV.KEYFORGE_TOKEN || '';
const KEY_ID = __ENV.KEYFORGE_KEY_ID || '';
const RATE = Number(__ENV.RATE || 2000);
const DURATION = __ENV.DURATION || '10s';

const rateLimited = new Counter('kf_rate_limited');
const serverErrors = new Counter('kf_server_errors');

export const options = {
  scenarios: {
    burst: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: DURATION,
      preAllocatedVUs: Number(__ENV.PRE_VUS || 128),
      maxVUs: Number(__ENV.MAX_VUS || 512),
    },
  },
  thresholds: {
    kf_server_errors: ['count==0'],
  },
};

export function setup() {
  if (!TOKEN || !KEY_ID) {
    throw new Error('KEYFORGE_TOKEN and KEYFORGE_KEY_ID are required');
  }
  return {
    headers: { Authorization: `Bearer ${TOKEN}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ keyId: KEY_ID, plaintext: 'YnVyc3Q=' }),
  };
}

export default function (data) {
  const response = http.post(`${BASE}/api/v1/crypto/encrypt`, data.body, { headers: data.headers });
  if (response.status === 429) {
    rateLimited.add(1);
    return;
  }
  if (response.status >= 500) {
    serverErrors.add(1);
    check(response, { 'no 5xx': () => false });
    return;
  }
  check(response, { 'expected 200 or 403': (r) => r.status === 200 || r.status === 403 });
}
