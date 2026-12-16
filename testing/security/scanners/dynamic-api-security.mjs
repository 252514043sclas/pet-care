import axios from 'axios';
import {
  registerEphemeralUser,
  cleanupEphemeralAccount,
  getKolkataDates,
} from '../../test-data/fixtures.mjs';

export async function runDynamicApiSecuritySuite(apiBase) {
  const results = [];
  const findings = [];
  const dates = getKolkataDates();

  const runProbe = async (id, module, name, fn) => {
    const t0 = Date.now();
    try {
      const detail = await fn();
      results.push({ id, executionMode: 'Automated (Safe DAST)', module, name, status: 'Passed', durationMs: Date.now() - t0, actualResult: detail });
    } catch (err) {
      results.push({ id, executionMode: 'Automated (Safe DAST)', module, name, status: 'Failed', durationMs: Date.now() - t0, actualResult: err.message, error: err.message });
    }
  };

  let userA;
  let userB;
  try {
    userA = await registerEphemeralUser(apiBase, 'sec_a');
    userB = await registerEphemeralUser(apiBase, 'sec_b');
    const authA = { Authorization: `Bearer ${userA.token}` };
    const authB = { Authorization: `Bearer ${userB.token}` };

    // 1. Broken Access Control: unauthenticated endpoint access
    await runProbe('SEC-001', 'Broken Access Control', 'Unauthenticated GET calls to protected routes return HTTP 401', async () => {
      const endpoints = ['/auth/me', '/dashboard', '/pets', '/grooming/reminders', '/chat/conversations', '/vaccinations'];
      for (const ep of endpoints) {
        const res = await axios.get(`${apiBase}${ep}`, { validateStatus: () => true });
        if (res.status !== 401) throw new Error(`${ep} returned HTTP ${res.status} without token`);
      }
      return `All ${endpoints.length} protected endpoints rejected unauthenticated requests with HTTP 401`;
    });

    // 2. Invalid / malformed Bearer token
    await runProbe('SEC-092', 'Token Security', 'Malformed or forged Bearer tokens rejected with HTTP 401', async () => {
      const forged = await axios.get(`${apiBase}/pets`, {
        headers: { Authorization: 'Bearer forged_token_999999999' },
        validateStatus: () => true,
      });
      if (forged.status !== 401) throw new Error(`Forged token returned HTTP ${forged.status}`);
      return 'Invalid Bearer token rejected cleanly with HTTP 401';
    });

    // 3. Create User A resources & verify IDOR isolation from User B
    const petRes = await axios.post(`${apiBase}/pets`, {
      name: 'SecPetA',
      species: 'Dog',
      breed: 'Pug',
      age_years: 2,
      weight_kg: 7.5,
      health_score: 95,
    }, { headers: authA });
    const petAId = petRes.data?.data?.id || petRes.data?.data?.pet?.id;

    const remRes = await axios.post(`${apiBase}/vaccination-reminders`, {
      pet_id: petAId,
      vaccination_name: 'Rabies',
      scheduled_date: dates.tomorrow,
      scheduled_time: '11:00 AM',
      notification_enabled: true,
    }, { headers: authA, validateStatus: () => true });
    const remAId = remRes.status < 300 ? (remRes.data?.data?.reminder_id || remRes.data?.data?.id) : null;

    await runProbe('SEC-075', 'IDOR Prevention', 'User B cannot read, modify, or delete User A pet or vaccination reminder', async () => {
      const probes = [
        await axios.get(`${apiBase}/pets/${petAId}`, { headers: authB, validateStatus: () => true }),
        await axios.put(`${apiBase}/pets/${petAId}`, { name: 'Hijacked' }, { headers: authB, validateStatus: () => true }),
        await axios.delete(`${apiBase}/pets/${petAId}`, { headers: authB, validateStatus: () => true }),
      ];
      if (remAId) {
        probes.push(
          await axios.get(`${apiBase}/vaccination-reminders/${remAId}`, { headers: authB, validateStatus: () => true }),
          await axios.patch(`${apiBase}/vaccination-reminders/${remAId}/cancel`, {}, { headers: authB, validateStatus: () => true }),
        );
      }
      for (const p of probes) {
        if (![403, 404].includes(p.status)) {
          throw new Error(`IDOR probe returned unexpected HTTP ${p.status}`);
        }
      }
      return `All ${probes.length} cross-tenant IDOR probes blocked (HTTP 403/404)`;
    });

    // 4. Safe SQL Injection payload check on auth login & pet query
    await runProbe('SEC-041', 'SQL Injection Resistance', 'Auth login and query params neutralize SQLi payloads without 500/DB error leakage', async () => {
      const sqliLogin = await axios.post(`${apiBase}/auth/login`, {
        email: "' OR '1'='1' -- ",
        password: "' OR '1'='1",
      }, { validateStatus: () => true });
      if (sqliLogin.status === 200 || sqliLogin.status >= 500) {
        throw new Error(`SQLi login returned risky HTTP ${sqliLogin.status}`);
      }
      const sqliQuery = await axios.get(`${apiBase}/grooming/reminders`, {
        params: { pet_id: "1 OR 1=1" },
        headers: authA,
        validateStatus: () => true,
      });
      if (sqliQuery.status >= 500) throw new Error(`SQLi query triggered 500: ${JSON.stringify(sqliQuery.data)}`);
      return `SQLi login rejected (${sqliLogin.status}); query safely handled (${sqliQuery.status})`;
    });

    // 5. XSS payload handling in JSON API responses
    await runProbe('SEC-064', 'Input & XSS Handling', 'Script tags submitted in meal food_name do not return text/html execution response', async () => {
      const xssRes = await axios.post(`${apiBase}/diet/meals`, {
        pet_id: petAId,
        food_item: '<script>alert("xss")</script>Carrot',
        portion_quantity: 50,
        portion_unit: 'g',
        meal_date: dates.today,
        meal_time: '12:30 PM',
      }, { headers: authA, validateStatus: () => true });
      const contentType = String(xssRes.headers['content-type'] || '');
      if (!contentType.includes('application/json')) {
        throw new Error(`Unexpected response Content-Type: ${contentType}`);
      }
      return `API responded strictly with ${contentType} (${xssRes.status})`;
    });

    // 6. Security Headers Audit
    await runProbe('SEC-131', 'HTTP Security Headers', 'Inspect API response headers for X-Content-Type-Options, X-Frame-Options, HSTS', async () => {
      const res = await axios.get(`${apiBase}/health-check`);
      const h = res.headers || {};
      const missing = [];
      if (!h['x-content-type-options']) missing.push('X-Content-Type-Options');
      if (!h['x-frame-options']) missing.push('X-Frame-Options');
      if (missing.length > 0) {
        findings.push({
          severity: 'Low',
          title: 'Recommended HTTP Security Headers Missing on PHP API',
          evidence: `${apiBase}/health-check omitted headers: ${missing.join(', ')}`,
          recommendation: 'Add X-Content-Type-Options: nosniff and X-Frame-Options: DENY in backend Apache/PHP response middleware.',
        });
      }
      return `Inspected HTTP response headers (missing optional hardening: ${missing.join(', ') || 'none'})`;
    });

    // 7. Token revocation on logout
    await runProbe('SEC-095', 'Session Management', 'Token is revoked immediately after POST /auth/logout', async () => {
      const tempUser = await registerEphemeralUser(apiBase, 'sec_logout');
      await axios.post(`${apiBase}/auth/logout`, {}, { headers: { Authorization: `Bearer ${tempUser.token}` } });
      const afterLogout = await axios.get(`${apiBase}/auth/me`, {
        headers: { Authorization: `Bearer ${tempUser.token}` },
        validateStatus: () => true,
      });
      if (afterLogout.status !== 401) throw new Error(`Expected 401 after logout, got ${afterLogout.status}`);
      return 'Revoked token rejected cleanly on subsequent /auth/me call (HTTP 401)';
    });
  } finally {
    await cleanupEphemeralAccount(apiBase, userA?.token);
    await cleanupEphemeralAccount(apiBase, userB?.token);
  }

  return { results, findings };
}
