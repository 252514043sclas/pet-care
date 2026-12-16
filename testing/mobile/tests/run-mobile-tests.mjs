import path from 'path';
import { execSync } from 'child_process';
import axios from 'axios';
import { loadTestingEnv } from '../../test-data/fixtures.mjs';
import { writeUnifiedReports } from '../../reporters/unified-reporter.mjs';
import { runMobileApiAndStaticChecks } from './mobile-api-sync.test.mjs';
import { runAppiumUiSuite } from './mobile-appium.e2e.mjs';

async function main() {
  const startedAt = new Date().toISOString();
  const repoRoot = path.resolve(process.cwd(), '..');
  const reportDir = path.resolve(process.cwd(), 'mobile/reports');
  const env = loadTestingEnv();
  const results = [];

  // 1. Run existing Android JVM Unit Tests (gradlew testDebugUnitTest)
  const gradleT0 = Date.now();
  try {
    const gradlew = process.platform === 'win32' ? 'gradlew.bat' : './gradlew';
    execSync(`${gradlew} testDebugUnitTest`, { cwd: repoRoot, stdio: 'pipe', timeout: 180000 });
    results.push({
      id: 'MOB-004',
      executionMode: 'Automated (Gradle Unit Test)',
      module: 'Android Core Unit Tests',
      name: 'Execute gradlew testDebugUnitTest (ExampleUnitTest)',
      status: 'Passed',
      durationMs: Date.now() - gradleT0,
      actualResult: 'Gradle testDebugUnitTest completed with exit code 0',
    });
  } catch (err) {
    results.push({
      id: 'MOB-004',
      executionMode: 'Automated (Gradle Unit Test)',
      module: 'Android Core Unit Tests',
      name: 'Execute gradlew testDebugUnitTest',
      status: 'Failed',
      durationMs: Date.now() - gradleT0,
      actualResult: 'Gradle unit test execution failed',
      error: err.message,
    });
  }

  // 2. Run static Android & live API sync checks matching Android Retrofit client
  let apiHealthy = false;
  try {
    const h = await axios.get(`${env.apiUrl}/health-check`, { timeout: 10000 });
    apiHealthy = h.status === 200;
  } catch {
    apiHealthy = false;
  }

  if (apiHealthy) {
    const mobileApiResults = await runMobileApiAndStaticChecks(repoRoot, env.apiUrl);
    results.push(...mobileApiResults);
  } else {
    results.push({
      id: 'MOB-015',
      executionMode: 'Automated (API Contract)',
      module: 'Mobile Backend API Sync',
      name: 'Mobile Retrofit API Contract Suite',
      status: 'Blocked',
      durationMs: 0,
      actualResult: `PHP backend unreachable at ${env.apiUrl}`,
    });
  }

  // 3. Optional Appium UI E2E Execution
  let appiumAvailable = false;
  if (env.runAppium) {
    try {
      const appiumStatus = await axios.get(`${env.appiumUrl}/status`, { timeout: 2000 });
      appiumAvailable = appiumStatus.status === 200;
    } catch {
      appiumAvailable = false;
    }
  }

  if (env.runAppium && appiumAvailable) {
    const uiResults = await runAppiumUiSuite(path.join(reportDir, 'screenshots'));
    results.push(...uiResults);
  } else {
    results.push({
      id: 'MOB-001',
      executionMode: 'Automated (Appium UI)',
      module: 'App Launch & Onboarding',
      name: 'Appium UiAutomator2 Interactive Device Suite',
      status: 'Blocked',
      durationMs: 0,
      actualResult: env.runAppium
        ? `Appium server not reachable at ${env.appiumUrl}`
        : 'Skipped interactively (set PETCARE_RUN_APPIUM=true with Appium + emulator running)',
    });
  }

  const finishedAt = new Date().toISOString();
  const { summary, paths } = writeUnifiedReports({
    suiteName: 'PetCare Mobile Application Testing (Android)',
    reportDir,
    filePrefix: 'mobile',
    startedAt,
    finishedAt,
    plannedTotalCases: 300,
    results,
    executionModeNote:
      'Executes Gradle JVM unit tests, AndroidManifest/APK checks, live Retrofit-equivalent API contract tests, and optional Appium UiAutomator2 UI tests. Remaining cases in Complete_Software_Testing_Suite.xlsx track manual device/emulator scenarios.',
    recommendations: [
      'Start Appium (npx appium) alongside an active Android emulator or device with PETCARE_RUN_APPIUM=true for live UI automation.',
      'Execute ./gradlew connectedDebugAndroidTest when an emulator is attached to run AccountReminderNotificationTest instrumentation tests.',
    ],
  });

  console.log(`Mobile Test Suite Summary: Executed=${summary.executed}, Passed=${summary.passed}, Failed=${summary.failed}, Blocked=${summary.blocked}`);
  console.log(`Reports saved under: ${paths.htmlPath}`);
  if (summary.failed > 0) process.exit(1);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
