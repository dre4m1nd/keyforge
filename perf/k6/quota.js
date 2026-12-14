import http from 'k6/http';
import { Counter } from 'k6/metrics';
import { check } from 'k6';

const BASE = (__ENV.KEYFORGE_BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const TOKEN = __ENV.KEYFORGE_TOKEN || '';
const KEY_ID = __ENV.KEYFORGE_KEY_ID || '';
const QUOTA = Number(__ENV.QUOTA || 20);
const ITERATIONS = Number(__ENV.ITERATIONS || 640);
const VUS = Number(__ENV.VUS || 64);

const success = new Counter('kf_success');
const quotaDenied = new Counter('kf_quota_denied');
const otherErrors = new Counter('kf_other_errors');

export const options = {
  scenarios: {
    quota: {
      executor: 'shared-iterations',
      vus: VUS,
      iterations: ITERATIONS,
      maxDuration: '2m',
    },
  },
  thresholds: {
    kf_success: [`count==${QUOTA}`],
    kf_quota_denied: [`count==${ITERATIONS - QUOTA}`],
    kf_other_errors: ['count==0'],
  },
};

export function setup() {
  if (!TOKEN || !KEY_ID) {
    throw new Error('KEYFORGE_TOKEN and KEYFORGE_KEY_ID are required');
  }
  return {
    headers: { Authorization: `Bearer ${TOKEN}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ keyId: KEY_ID, plaintext: 'Y29uY3VycmVudA==' }),
  };
}

export default function (data) {
  const response = http.post(`${BASE}/api/v1/crypto/encrypt`, data.body, { headers: data.headers });
  if (response.status === 200) {
    success.add(1);
    return;
  }
  if (response.status === 403 && response.json('code') === 'KF-2004') {
    quotaDenied.add(1);
    return;
  }
  otherErrors.add(1);
  check(response, { 'unexpected status': () => false });
}
