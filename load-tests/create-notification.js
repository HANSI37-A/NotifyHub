// k6 load test: creates email notifications at a steady rate and reports latency.
//
// Run (k6 installed):
//   k6 run load-tests/create-notification.js
// Run with Docker (no install needed, Windows PowerShell):
//   docker run --rm -i -v ${PWD}/load-tests:/scripts -e BASE_URL=http://host.docker.internal:8080 grafana/k6 run /scripts/create-notification.js
//
// Settings (environment variables):
//   BASE_URL       default http://localhost:8080
//   ADMIN_TOKEN    default dev-admin-token
//   RATE           requests per second, default 50
//   DURATION       default 30s
//   DRAIN_SECONDS  how long to wait for workers before counting results, default 20
//
// IMPORTANT: start the app with a higher rate limit, or the per-tenant limiter will answer 429:
//   NOTIFYHUB_RATE_LIMIT_CAPACITY=5000  NOTIFYHUB_RATE_LIMIT_REFILL_PER_SECOND=2000

import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const ADMIN_TOKEN = __ENV.ADMIN_TOKEN || 'dev-admin-token';
const RATE = parseInt(__ENV.RATE || '50', 10);
const DURATION = __ENV.DURATION || '30s';
const DRAIN_SECONDS = parseInt(__ENV.DRAIN_SECONDS || '20', 10);

export const options = {
  scenarios: {
    create_notifications: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: DURATION,
      preAllocatedVUs: 50,
      maxVUs: 300,
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{name:create_notification}': ['p(95)<500'],
    checks: ['rate>0.99'],
  },
};

function jsonHeaders(extra) {
  return Object.assign({ 'Content-Type': 'application/json' }, extra || {});
}

// Runs once: creates a fresh tenant and template for this test.
export function setup() {
  const tenant = http.post(
    `${BASE_URL}/admin/tenants`,
    JSON.stringify({ name: `k6-${Date.now()}` }),
    { headers: jsonHeaders({ 'X-Admin-Token': ADMIN_TOKEN }) },
  );
  if (tenant.status !== 201) {
    throw new Error(`Could not create tenant (HTTP ${tenant.status}): ${tenant.body}`);
  }
  const apiKey = tenant.json('apiKey');

  const template = http.post(
    `${BASE_URL}/v1/templates`,
    JSON.stringify({ name: 'k6-load', channel: 'EMAIL', subject: 'Load test {{n}}', body: 'Message {{n}}' }),
    { headers: jsonHeaders({ 'X-API-Key': apiKey }) },
  );
  if (template.status !== 201) {
    throw new Error(`Could not create template (HTTP ${template.status}): ${template.body}`);
  }
  return { apiKey, templateId: template.json('id') };
}

export default function (data) {
  const n = `${__VU}-${__ITER}`;
  const response = http.post(
    `${BASE_URL}/v1/notifications`,
    JSON.stringify({
      channel: 'EMAIL',
      recipient: `load-${n}@example.com`,
      templateId: data.templateId,
      variables: { n },
    }),
    {
      headers: jsonHeaders({ 'X-API-Key': data.apiKey }),
      tags: { name: 'create_notification' },
    },
  );
  check(response, { 'accepted (202)': (r) => r.status === 202 });
}

// Runs once at the end: waits for the workers, then prints how many notifications ended in each status.
export function teardown(data) {
  sleep(DRAIN_SECONDS);
  for (const status of ['QUEUED', 'PROCESSING', 'RETRYING', 'SENT', 'FAILED']) {
    const response = http.get(`${BASE_URL}/v1/notifications?status=${status}&size=1`, {
      headers: { 'X-API-Key': data.apiKey },
    });
    console.log(`${status}: ${response.status === 200 ? response.json('totalElements') : 'HTTP ' + response.status}`);
  }
}
