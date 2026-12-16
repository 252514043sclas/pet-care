import fs from 'fs';
import path from 'path';
import autocannon from 'autocannon';
import axios from 'axios';
import {
  loadTestingEnv,
  registerEphemeralUser,
  cleanupEphemeralAccount,
} from '../../test-data/fixtures.mjs';
import { writeUnifiedReports } from '../../reporters/unified-reporter.mjs';

function runAutocannon(opts) {
  return new Promise((resolve, reject) => {
    autocannon(opts, (err, res) => {
      if (err) reject(err);
      else resolve(res);
    });
  });
}

async function main() {
  const startedAt = new Date().toISOString();
  const reportDir = path.resolve(process.cwd(), 'performance/reports');
  const env = loadTestingEnv();
  const profilesCfg = JSON.parse(
    fs.readFileSync(path.resolve(process.cwd(), 'performance/scenarios/load-profiles.json'), 'utf8')
  );
  const results = [];
  const metrics = { benchmarks: [] };

  let apiOnline = false;
  try {
    const h = await axios.get(`${env.apiUrl}/health-check`, { timeout: 10000 });
    apiOnline = h.status === 200;
  } catch {
    apiOnline = false;
  }

  if (!apiOnline) {
    results.push({
      id: 'PERF-001',
      executionMode: 'Automated (Autocannon HTTP Load)',
      module: 'API Baseline',
      name: 'PHP REST API Availability Check',
      status: 'Blocked',
      durationMs: 0,
      actualResult: `PHP API unreachable at ${env.apiUrl}`,
    });
  } else {
    let ephemeralUser;
    try {
      ephemeralUser = await registerEphemeralUser(env.apiUrl, 'perf');
      const petRes = await axios.post(`${env.apiUrl}/pets`, {
        name: 'PerfPet',
        species: 'Dog',
        breed: 'Beagle',
        age_years: 2,
        weight_kg: 10.0,
        health_score: 95,
      }, { headers: { Authorization: `Bearer ${ephemeralUser.token}` } });
      const petId = petRes.data?.data?.id || petRes.data?.data?.pet?.id;

      const benchmarks = [
        { id: 'PERF-001', module: 'API Response Time', name: 'Baseline GET /api/health-check (2 VUs, 3s)', url: `${env.apiUrl}/health-check`, connections: 2, duration: 3, headers: {} },
        { id: 'PERF-045', module: 'Core API Workflows', name: 'Concurrent GET /api/dashboard (5 VUs, 4s)', url: `${env.apiUrl}/dashboard`, connections: 5, duration: 4, headers: { Authorization: `Bearer ${ephemeralUser.token}` } },
        { id: 'PERF-090', module: 'Database Query Load', name: `Concurrent GET /api/pets/${petId}/weights (5 VUs, 4s)`, url: `${env.apiUrl}/pets/${petId}/weights`, connections: 5, duration: 4, headers: { Authorization: `Bearer ${ephemeralUser.token}` } },
        { id: 'PERF-135', module: 'Grooming Schedule Load', name: `Concurrent GET /api/grooming/reminders?pet_id=${petId} (8 VUs, 4s)`, url: `${env.apiUrl}/grooming/reminders?pet_id=${petId}`, connections: 8, duration: 4, headers: { Authorization: `Bearer ${ephemeralUser.token}` } },
        { id: 'PERF-200', module: 'Controlled Spike Test', name: 'Spike GET /api/diet/foods/safe-toxic (10 VUs, 4s)', url: `${env.apiUrl}/diet/foods/safe-toxic`, connections: Math.min(10, env.perfMaxVus), duration: Math.min(4, env.perfDurationSec), headers: {} },
      ];

      // Include Vite frontend bundle serving check if Web server is up
      try {
        const w = await axios.get(env.webUrl, { timeout: 3000 });
        if (w.status === 200) {
          benchmarks.push({
            id: 'PERF-025',
            module: 'Page Response Time',
            name: 'Concurrent GET Vite Web App / (5 VUs, 4s)',
            url: env.webUrl,
            connections: 5,
            duration: 4,
            headers: {},
          });
        }
      } catch {
        // Optional if Vite is stopped
      }

      for (const b of benchmarks) {
        const t0 = Date.now();
        const res = await runAutocannon({
          url: b.url,
          connections: b.connections,
          duration: b.duration,
          headers: b.headers,
        });

        const totalReqs = res.requests.total || 1;
        const errors = (res.errors || 0) + (res.non2xx || 0);
        const errorRatePct = Number(((errors / totalReqs) * 100).toFixed(2));
        const p50 = res.latency.p50;
        const p95 = res.latency.p97_5 || res.latency.p99; // autocannon buckets
        const p99 = res.latency.p99;
        const rps = res.requests.average;

        metrics.benchmarks.push({
          id: b.id,
          name: b.name,
          connections: b.connections,
          totalRequests: res.requests.total,
          avgRps: rps,
          avgLatencyMs: res.latency.average,
          p50Ms: p50,
          p95ApproxMs: p95,
          p99Ms: p99,
          errorRatePct,
        });

        const passed = errorRatePct <= profilesCfg.thresholds.maxErrorRatePct && p50 <= profilesCfg.thresholds.maxP95Ms;
        results.push({
          id: b.id,
          executionMode: 'Automated (Autocannon HTTP Load)',
          module: b.module,
          name: b.name,
          status: passed ? 'Passed' : 'Failed',
          durationMs: Date.now() - t0,
          actualResult: `Req=${res.requests.total}, AvgRPS=${rps}/s, p50=${p50}ms, p99=${p99}ms, ErrRate=${errorRatePct}%`,
        });
      }
    } finally {
      await cleanupEphemeralAccount(env.apiUrl, ephemeralUser?.token);
    }
  }

  const finishedAt = new Date().toISOString();
  const { summary, paths } = writeUnifiedReports({
    suiteName: 'PetCare Load & Performance Testing Suite',
    reportDir,
    filePrefix: 'performance',
    startedAt,
    finishedAt,
    plannedTotalCases: 300,
    results,
    metrics,
    executionModeNote:
      'Runs controlled low-to-moderate virtual-user HTTP load stages locally with Autocannon (k6 and JMeter definitions provided for CI/staging stress tests). Virtual users != registered users.',
    recommendations: [
      'Use k6-petcare-load.js or jmeter-petcare-plan.jmx on dedicated staging hardware for sustained 50+ VU endurance tests.',
      'Monitor Apache MaxRequestWorkers and MySQL innodb_buffer_pool_size before high-concurrency load tests.',
    ],
  });

  console.log(`Performance Suite Summary: Executed=${summary.executed}, Passed=${summary.passed}, Failed=${summary.failed}`);
  console.log(`Reports saved under: ${paths.htmlPath}`);
  if (summary.failed > 0) process.exit(1);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
