import path from 'path';
import axios from 'axios';
import { loadTestingEnv } from '../../test-data/fixtures.mjs';
import { writeUnifiedReports } from '../../reporters/unified-reporter.mjs';
import { runStaticSecurityAudit } from './static-security-audit.mjs';
import { runDynamicApiSecuritySuite } from './dynamic-api-security.mjs';

async function main() {
  const startedAt = new Date().toISOString();
  const repoRoot = path.resolve(process.cwd(), '..');
  const reportDir = path.resolve(process.cwd(), 'security/reports');
  const env = loadTestingEnv();

  const sast = await runStaticSecurityAudit(repoRoot);
  const results = [...sast.results];
  const findings = [...sast.findings];

  let apiOnline = false;
  try {
    const h = await axios.get(`${env.apiUrl}/health-check`, { timeout: 10000 });
    apiOnline = h.status === 200;
  } catch {
    apiOnline = false;
  }

  if (apiOnline) {
    const dast = await runDynamicApiSecuritySuite(env.apiUrl);
    results.push(...dast.results);
    findings.push(...dast.findings);
  } else {
    results.push({
      id: 'SEC-001',
      executionMode: 'Automated (Safe DAST)',
      module: 'API Security',
      name: 'Safe Dynamic API Security Probes',
      status: 'Blocked',
      durationMs: 0,
      actualResult: `Target API not reachable at ${env.apiUrl}`,
    });
  }

  const finishedAt = new Date().toISOString();
  const { summary, paths } = writeUnifiedReports({
    suiteName: 'PetCare Security & Vulnerability Testing Suite',
    reportDir,
    filePrefix: 'security',
    startedAt,
    finishedAt,
    plannedTotalCases: 300,
    results,
    findings,
    executionModeNote:
      'Executes non-destructive SAST code/manifest audits and safe local DAST probes with automatic test account cleanup.',
    recommendations: [
      'Restrict CorsMiddleware Access-Control-Allow-Origin to trusted production web origins.',
      'Disable android:usesCleartextTraffic in Android release builds and apply strict HTTP security headers.',
      'Run OWASP ZAP & Semgrep in CI or Docker with configurations under testing/security/configurations/.',
    ],
  });

  console.log(`Security Suite Summary: Executed=${summary.executed}, Passed=${summary.passed}, Failed=${summary.failed}, Findings=${findings.length}`);
  console.log(`Reports saved under: ${paths.htmlPath}`);
  if (summary.failed > 0) process.exit(1);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
