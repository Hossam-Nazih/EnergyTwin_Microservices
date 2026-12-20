import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 10,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.02'],
    http_req_duration: ['p(95)<500'],
  },
};

const BASE = __ENV.BASE_URL || 'http://localhost:8080';

export function setup() {
  http.post(
    `${BASE}/api/auth/register`,
    JSON.stringify({ username: 'k6user', email: 'k6user@example.com', password: 'k6-password-123' }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  const login = http.post(
    `${BASE}/api/auth/login`,
    JSON.stringify({ username: 'k6user', password: 'k6-password-123' }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  return { token: login.json('accessToken') };
}

export default function (data) {
  const params = { headers: { Authorization: `Bearer ${data.token}` } };
  const r1 = http.get(`${BASE}/api/thresholds`, params);
  check(r1, { 'thresholds 200': (r) => r.status === 200 });

  const r2 = http.get(`${BASE}/api/alerts?page=0&size=20`, params);
  check(r2, { 'alerts 200': (r) => r.status === 200 });
  sleep(0.2);
}

