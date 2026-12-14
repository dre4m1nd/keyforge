import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';

export const BASE_URL = (process.env.KEYFORGE_BASE_URL ?? 'http://127.0.0.1:8080').replace(/\/+$/, '');

/**
 * Minimal API client. No third-party deps: Node >=24 fetch + test runner.
 */
export async function api(method, path, { token, body, headers = {}, timeoutMs = 20000 } = {}) {
  const requestHeaders = {
    accept: 'application/json',
    'x-request-id': randomUUID(),
    ...(body !== undefined ? { 'content-type': 'application/json' } : {}),
    ...(token ? { authorization: `Bearer ${token}` } : {}),
    ...headers,
  };

  let response;
  try {
    response = await fetch(`${BASE_URL}${path}`, {
      method,
      headers: requestHeaders,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: AbortSignal.timeout(timeoutMs),
    });
  } catch (error) {
    throw new Error(
      `KeyForge API unreachable at ${BASE_URL}${path}: ${error.message}. ` +
        'Start the backend first (scripts/dev.sh or scripts/run.sh).',
    );
  }

  const text = await response.text();
  let json;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = undefined;
    }
  }
  return { status: response.status, headers: response.headers, json, text };
}

export function codeOf(response) {
  return response.json?.code;
}

export function expectStatus(response, status, context = '') {
  assert.equal(
    response.status,
    status,
    `${context} expected HTTP ${status}, got ${response.status}: ${response.text?.slice(0, 400)}`,
  );
}

export function expectOk(response, context = '') {
  expectStatus(response, 200, context);
}

export function expectCreated(response, context = '') {
  expectStatus(response, 201, context);
}

export function expectNoContent(response, context = '') {
  expectStatus(response, 204, context);
}

export function expectProblem(response, status, code, context = '') {
  expectStatus(response, status, context);
  assert.ok(
    (response.headers.get('content-type') ?? '').includes('application/problem+json'),
    `${context} expected application/problem+json, got ${response.headers.get('content-type')}`,
  );
  assert.equal(
    codeOf(response),
    code,
    `${context} expected code ${code}, got ${codeOf(response)}: ${response.text?.slice(0, 400)}`,
  );
}

export function expectJson(response, context = '') {
  assert.ok(response.json && typeof response.json === 'object', `${context} expected JSON object: ${response.text?.slice(0, 200)}`);
  return response.json;
}

export function b64(value) {
  return Buffer.from(value).toString('base64');
}

export function unb64(value) {
  return Buffer.from(value, 'base64');
}
