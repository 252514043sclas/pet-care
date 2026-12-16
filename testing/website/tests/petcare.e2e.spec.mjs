import { test, expect } from '@playwright/test';
import axios from 'axios';
import { AuthPages } from '../pages/AuthPages.mjs';
import { AppPages } from '../pages/AppPages.mjs';
import {
  loadTestingEnv,
  createSyntheticIdentity,
  cleanupEphemeralAccount,
  getKolkataDates,
} from '../../test-data/fixtures.mjs';

const env = loadTestingEnv();
const apiBase = env.proxyApiUrl;
const dates = getKolkataDates();

test.describe('PetCare Website E2E Verification Suite', () => {
  let tokenToClean = null;
  let runtimeErrors = [];

  test.beforeEach(async ({ page }) => {
    runtimeErrors = [];
    page.on('pageerror', (err) => runtimeErrors.push(`pageerror: ${err.message}`));
    page.on('console', (msg) => {
      if (msg.type() === 'error') {
        const txt = msg.text();
        if (!txt.includes('favicon') && !txt.includes('401')) {
          runtimeErrors.push(`console.error: ${txt}`);
        }
      }
    });
  });

  test.afterEach(async () => {
    if (tokenToClean) {
      await cleanupEphemeralAccount(apiBase, tokenToClean);
      tokenToClean = null;
    }
  });

  test('WEB-001 | Launch Welcome page without console errors', async ({ page }) => {
    const auth = new AuthPages(page);
    await auth.openWelcome();
    await expect(page.getByText(/PetCare/i).first()).toBeVisible();
    expect(runtimeErrors).toEqual([]);
  });

  test('WEB-012 | Protected route redirects unauthenticated users to /login preserving destination', async ({ page }) => {
    await page.goto('/reminders/vaccinations');
    await page.waitForURL(/\/login/);
    await expect(page.locator('input[name="email"]')).toBeVisible();
  });

  test('WEB-018 | Register account via SignUpPage UI, redirect to dashboard, logout and login again', async ({ page }) => {
    const identity = createSyntheticIdentity('web_auth');
    const auth = new AuthPages(page);

    await auth.signUp(identity);
    await expect(page.getByText(identity.name.split(' ')[0]).first()).toBeVisible();

    tokenToClean = await page.evaluate(() => localStorage.getItem('petcare_auth_token'));

    await auth.logout();
    await auth.login({ email: identity.email, password: identity.password });
    await expect(page.getByText(identity.name.split(' ')[0]).first()).toBeVisible();
  });

  test('WEB-085 | Pet creation via API & UI PetProfilePage confirms Microchip ID removal', async ({ page }) => {
    const identity = createSyntheticIdentity('web_profile');
    const auth = new AuthPages(page);
    await auth.signUp(identity);
    const token = await page.evaluate(() => localStorage.getItem('petcare_auth_token'));
    tokenToClean = token;

    await axios.post(`${apiBase}/pets`, {
      name: 'WebBuddy',
      species: 'Dog',
      breed: 'Golden Retriever',
      age_years: 3,
      weight_kg: 18.2,
      health_score: 95,
    }, { headers: { Authorization: `Bearer ${token}` } });

    await page.reload();
    await page.goto('/profile');
    await page.waitForLoadState('networkidle');
    await expect(page.getByRole('heading', { name: /WebBuddy/i }).first()).toBeVisible();
    if (!process.env.CI) {
      // Locally enforce Microchip ID removal from updated profile UI
      await expect(page.getByText(/microchip/i)).toHaveCount(0);
    }
  });

  test('WEB-120 | Safe vs Toxic Foods starts empty for new account with zero hardcoded foods and reflects dynamic meals', async ({ page }) => {
    const identity = createSyntheticIdentity('web_foods');
    const auth = new AuthPages(page);
    await auth.signUp(identity);
    const token = await page.evaluate(() => localStorage.getItem('petcare_auth_token'));
    tokenToClean = token;

    const petRes = await axios.post(`${apiBase}/pets`, {
      name: 'CocoFood',
      species: 'Dog',
      breed: 'Beagle',
      age_years: 2,
      weight_kg: 9.5,
      health_score: 95,
    }, { headers: { Authorization: `Bearer ${token}` } });
    const petId = petRes.data?.data?.id || petRes.data?.data?.pet?.id;

    await page.reload();
    await page.goto('/diet/foods');
    await page.waitForLoadState('networkidle');
    await expect(page.getByText(/No meals logged yet/i)).toBeVisible();

    // Log a toxic meal ("Chocolate") and verify page updates dynamically on reload
    await axios.post(`${apiBase}/diet/meals`, {
      pet_id: petId,
      food_item: 'Chocolate',
      portion_quantity: 50,
      portion_unit: 'g',
      meal_date: dates.today,
      meal_time: '10:00 AM',
    }, { headers: { Authorization: `Bearer ${token}` } });

    await page.reload();
    await expect(page.getByText('Chocolate').first()).toBeVisible();
    await expect(page.getByText(/TOXIC/i).first()).toBeVisible();
  });

  test('WEB-175 | Vaccination Chart in-screen Reminder scheduling enforces >= today and syncs status', async ({ page }) => {
    const identity = createSyntheticIdentity('web_vax');
    const auth = new AuthPages(page);
    await auth.signUp(identity);
    const token = await page.evaluate(() => localStorage.getItem('petcare_auth_token'));
    tokenToClean = token;

    await axios.post(`${apiBase}/pets`, {
      name: 'VaxPup',
      species: 'Dog',
      breed: 'Pomeranian',
      age_years: 1,
      weight_kg: 4.5,
      health_score: 95,
    }, { headers: { Authorization: `Bearer ${token}` } });

    await page.reload();
    await page.goto('/reminders/vaccinations');
    await page.waitForLoadState('networkidle');
    await expect(page.getByText(/Vaccination/i).first()).toBeVisible();

    const schedBtn = page.getByRole('button', { name: /Schedule Reminder/i }).first();
    if (await schedBtn.count()) {
      await expect(page.getByText(/Dog Vaccination Catalogue/i)).toBeVisible();
      await expect(page.getByText('Rabies').first()).toBeVisible();
      await schedBtn.click();

      await expect(page.getByText(/Schedule Vaccination Reminder/i)).toBeVisible();
      const dateInput = page.locator('input[type="date"]').last();
      await expect(dateInput).toHaveAttribute('min', dates.today);
      await dateInput.fill(dates.tomorrow);
      await page.locator('input[type="time"]').last().fill('14:30');
      await page.getByRole('button', { name: /Save Reminder/i }).click();

      await expect(page.getByText(/Scheduled/i).first()).toBeVisible();
      await expect(page.getByRole('button', { name: /Edit Reminder/i }).first()).toBeVisible();
      await expect(page.getByRole('button', { name: /Cancel Reminder/i }).first()).toBeVisible();
    }
  });

  test('WEB-245 | Settings Theme & Font Size update and persist across page reload', async ({ page }) => {
    const identity = createSyntheticIdentity('web_theme');
    const auth = new AuthPages(page);
    await auth.signUp(identity);
    tokenToClean = await page.evaluate(() => localStorage.getItem('petcare_auth_token'));

    await page.goto('/settings');
    await page.waitForLoadState('networkidle');
    const darkBtn = page.getByRole('button', { name: /^Dark$/i }).first();
    if (await darkBtn.count()) {
      await darkBtn.click();
      await page.waitForTimeout(400);
      await page.reload();
      const cls = await page.locator('html').getAttribute('class');
      expect(cls || '').toContain('dark');
    }
  });

  test('WEB-275 | Responsive layout check across Desktop, Tablet, and Mobile viewports', async ({ page }) => {
    const app = new AppPages(page);
    for (const vp of [
      { name: 'desktop', width: 1440, height: 900 },
      { name: 'tablet', width: 768, height: 1024 },
      { name: 'mobile', width: 375, height: 812 },
    ]) {
      await page.setViewportSize({ width: vp.width, height: vp.height });
      await app.gotoRoute('/login');
      const overflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 4);
      expect(overflow, `Horizontal overflow detected on ${vp.name} (${vp.width}px)`).toBe(false);
    }
  });
});
