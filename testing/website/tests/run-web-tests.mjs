import { execSync } from 'child_process';
import fs from 'fs';
import path from 'path';
import axios from 'axios';
import { loadTestingEnv } from '../../test-data/fixtures.mjs';
import { writeUnifiedReports } from '../../reporters/unified-reporter.mjs';

async function main() {
  const startedAt = new Date().toISOString();
  const reportDir = path.resolve(process.cwd(), 'website/reports');
  const env = loadTestingEnv();
  fs.mkdirSync(reportDir, { recursive: true });

  // Verify local web & PHP API availability before running Playwright UI suite
  let webReady = false;
  try {
    const r1 = await axios.get(env.webUrl, { timeout: 10000 });
    const r2 = await axios.get(`${env.proxyApiUrl}/health-check`, { timeout: 10000 });
    webReady = r1.status === 200 && r2.status === 200;
  } catch {
    webReady = false;
  }

  const results = [];
  if (!webReady) {
    results.push({
      id: 'WEB-001',
      executionMode: 'Automated (Playwright Browser)',
      module: 'Website Environment',
      name: 'Verify Vite web app and PHP proxy backend availability',
      status: 'Blocked',
      durationMs: 0,
      actualResult: `Web app (${env.webUrl}) or API proxy (${env.proxyApiUrl}) not reachable`,
    });
  } else {
    try {
      execSync('npx playwright test --config=website/config/playwright.config.mjs', {
        cwd: process.cwd(),
        stdio: 'inherit',
        timeout: 240000,
      });
    } catch {
      // Parse playwright-raw.json regardless of exit code
    }

    const rawPath = path.join(reportDir, 'playwright-raw.json');
    if (fs.existsSync(rawPath)) {
      const raw = JSON.parse(fs.readFileSync(rawPath, 'utf8'));
      const walkSuites = (suites) => {
        for (const s of suites || []) {
          for (const spec of s.specs || []) {
            const parts = String(spec.title || '').split('|').map((x) => x.trim());
            const id = parts[0]?.startsWith('WEB-') ? parts[0] : 'WEB-AUTO';
            const name = parts[1] || spec.title;
            const t = spec.tests?.[0];
            const res = t?.results?.[0];
            const passed = res?.status === 'passed';
            const screenshotAtt = (res?.attachments || []).find((a) => a.contentType?.startsWith('image/'));
            results.push({
              id,
              executionMode: 'Automated (Playwright Browser)',
              module: s.title || 'Web UI',
              name,
              status: passed ? 'Passed' : 'Failed',
              durationMs: res?.duration || 0,
              actualResult: passed ? 'Verified live in headless Chromium/Chrome browser' : (res?.error?.message || 'Playwright assertion failed'),
              error: passed ? '' : (res?.error?.message || 'Failed'),
              screenshot: screenshotAtt?.path || '',
            });
          }
          walkSuites(s.suites);
        }
      };
      walkSuites(raw.suites);
    }
  }

  const finishedAt = new Date().toISOString();
  const { summary, paths } = writeUnifiedReports({
    suiteName: 'PetCare Website Automation Testing (React + Vite)',
    reportDir,
    filePrefix: 'web',
    startedAt,
    finishedAt,
    plannedTotalCases: 300,
    results,
    executionModeNote:
      'Executes real headless browser Playwright specs against live Vite + PHP REST API using ephemeral accounts cleaned up automatically.',
    recommendations: [
      'Ensure Vite dev server and XAMPP Apache/MySQL are running before invoking npm run test:web locally.',
      'Expand playwright specs to cover additional edge cases mapped in Complete_Software_Testing_Suite.xlsx.',
    ],
  });

  console.log(`Web Test Suite Summary: Executed=${summary.executed}, Passed=${summary.passed}, Failed=${summary.failed}, Blocked=${summary.blocked}`);
  console.log(`Reports saved under: ${paths.htmlPath}`);
  if (summary.failed > 0) process.exit(1);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
