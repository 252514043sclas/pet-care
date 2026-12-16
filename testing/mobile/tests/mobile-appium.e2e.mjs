import path from 'path';
import fs from 'fs';
import { remote } from 'webdriverio';
import { getAppiumConnectionOptions } from '../config/appium.config.mjs';
import { AuthScreens } from '../pages/AuthScreens.mjs';
import { DashboardHomeScreen, VaccinationMobileScreen, SettingsMobileScreen } from '../pages/PetCareScreens.mjs';
import { registerEphemeralUser, cleanupEphemeralAccount, loadTestingEnv } from '../../test-data/fixtures.mjs';

export async function runAppiumUiSuite(screenshotDir) {
  fs.mkdirSync(screenshotDir, { recursive: true });
  const env = loadTestingEnv();
  const user = await registerEphemeralUser(env.apiUrl, 'appium');
  let driver;
  const results = [];

  try {
    driver = await remote(getAppiumConnectionOptions());
    const auth = new AuthScreens(driver);
    const home = new DashboardHomeScreen(driver);
    const vax = new VaccinationMobileScreen(driver);
    const settings = new SettingsMobileScreen(driver);

    const runStep = async (id, module, name, fn) => {
      const t0 = Date.now();
      try {
        await fn();
        results.push({ id, executionMode: 'Automated (Appium UI)', module, name, status: 'Passed', durationMs: Date.now() - t0, actualResult: 'UI action verified on Android device' });
      } catch (err) {
        const shot = path.join(screenshotDir, `${id}-failure.png`);
        try { await auth.captureScreenshot(shot); } catch {}
        results.push({ id, executionMode: 'Automated (Appium UI)', module, name, status: 'Failed', durationMs: Date.now() - t0, actualResult: 'UI failure captured', error: err.message, screenshot: shot });
      }
    };

    await runStep('MOB-001', 'App Launch & Onboarding', 'Launch app and skip/complete OnboardingActivity', async () => {
      await auth.skipOnboardingIfPresent();
    });

    await runStep('MOB-021', 'Authentication', 'Login via LoginActivity with valid account', async () => {
      await auth.fillLogin(user.email, user.password);
      await (await home.byContentDesc('Home')).waitForDisplayed({ timeout: 15000 });
    });

    await runStep('MOB-091', 'Bottom Navigation', 'Switch icon-only bottom navigation tabs (Home -> Diet -> Care -> Profile -> Home)', async () => {
      for (const tab of ['Diet', 'Care', 'Profile', 'Home']) {
        await home.navigateBottomTab(tab);
      }
    });

    await runStep('MOB-165', 'Vaccinations', 'Open VaccinationDetailActivity and display Schedule Reminder dialog', async () => {
      await home.openVaccinations();
      await vax.tapScheduleReminder();
    });

    await runStep('MOB-290', 'Session & Logout', 'Open Settings and log out cleanly', async () => {
      await home.navigateBottomTab('Profile');
      await settings.tapLogout();
    });
  } finally {
    if (driver) await driver.deleteSession().catch(() => {});
    await cleanupEphemeralAccount(env.apiUrl, user.token);
  }
  return results;
}
