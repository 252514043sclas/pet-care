import http from 'k6/http';
import { check, sleep } from 'k6';

const API_BASE = __ENV.PETCARE_API_URL || 'http://localhost/petcare/public/api';
const TEST_EMAIL = __ENV.PETCARE_TEST_EMAIL || '';
const TEST_PASSWORD = __ENV.PETCARE_TEST_PASSWORD || '';

export const options = {
  stages: [
    { duration: '15s', target: 3 },
    { duration: '30s', target: 8 },
    { duration: '15s', target: 15 },
    { duration: '10s', target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<1000'],
    http_req_failed: ['rate<0.02'],
  },
};

export function setup() {
  if (!TEST_EMAIL || !TEST_PASSWORD) {
    return { token: null };
  }
  const loginRes = http.post(`${API_BASE}/auth/login`, JSON.stringify({
    email: TEST_EMAIL,
    password: TEST_PASSWORD,
  }), { headers: { 'Content-Type': 'application/json' } });

  const body = loginRes.json();
  return { token: body?.data?.token || null };
}

export default function (data) {
  const healthRes = http.get(`${API_BASE}/health-check`);
  check(healthRes, { 'health status 200': (r) => r.status === 200 });

  const foodsRes = http.get(`${API_BASE}/diet/foods/safe-toxic`);
  check(foodsRes, { 'foods reference status 200': (r) => r.status === 200 });

  if (data.token) {
    const authHeaders = { headers: { Authorization: `Bearer ${data.token}` } };
    const dashRes = http.get(`${API_BASE}/dashboard`, authHeaders);
    check(dashRes, { 'dashboard status 200': (r) => r.status === 200 });

    const petsRes = http.get(`${API_BASE}/pets`, authHeaders);
    check(petsRes, { 'pets list status 200': (r) => r.status === 200 });
  }

  sleep(0.5);
}
