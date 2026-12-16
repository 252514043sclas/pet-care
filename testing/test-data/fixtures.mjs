import fs from 'fs';
import path from 'path';
import axios from 'axios';

export function loadTestingEnv() {
  const envFile = path.resolve(process.cwd(), '.env');
  const values = {};
  if (fs.existsSync(envFile)) {
    for (const line of fs.readFileSync(envFile, 'utf8').split(/\r?\n/)) {
      const trimmed = line.trim();
      if (!trimmed || trimmed.startsWith('#')) continue;
      const idx = trimmed.indexOf('=');
      if (idx > 0) {
        const key = trimmed.slice(0, idx).trim();
        const val = trimmed.slice(idx + 1).trim();
        values[key] = val;
      }
    }
  }
  return {
    webUrl: process.env.PETCARE_WEB_URL || values.PETCARE_WEB_URL || 'http://127.0.0.1:5173',
    apiUrl: process.env.PETCARE_API_URL || values.PETCARE_API_URL || 'http://127.0.0.1/petcare/public/api',
    proxyApiUrl: process.env.PETCARE_WEB_PROXY_API_URL || values.PETCARE_WEB_PROXY_API_URL || 'http://localhost:5173/api',
    apkPath: process.env.ANDROID_APK_PATH || values.ANDROID_APK_PATH || '../app/build/outputs/apk/debug/app-debug.apk',
    appiumUrl: process.env.APPIUM_SERVER_URL || values.APPIUM_SERVER_URL || 'http://127.0.0.1:4723',
    deviceName: process.env.ANDROID_DEVICE_NAME || values.ANDROID_DEVICE_NAME || 'emulator-5554',
    runAppium: (process.env.PETCARE_RUN_APPIUM || values.PETCARE_RUN_APPIUM || 'false').toLowerCase() === 'true',
    perfMaxVus: Number(process.env.PERF_MAX_VUS || values.PERF_MAX_VUS || 10),
    perfDurationSec: Number(process.env.PERF_DURATION_SECONDS || values.PERF_DURATION_SECONDS || 5),
  };
}

export function createSyntheticIdentity(tag = 'qa') {
  const rand = `${Date.now()}_${Math.floor(1000 + Math.random() * 9000)}`;
  return {
    name: `QA ${tag.toUpperCase()} User`,
    email: `qa_${tag}_${rand}@petcare.test.local`,
    password: `QaPass!${rand.slice(-6)}`,
  };
}

export async function registerEphemeralUser(apiBase, tag = 'qa') {
  const identity = createSyntheticIdentity(tag);
  const res = await axios.post(`${apiBase}/auth/register`, {
    name: identity.name,
    email: identity.email,
    password: identity.password,
    password_confirmation: identity.password,
  }, { validateStatus: () => true });

  if (res.status < 200 || res.status >= 300 || !res.data?.data?.token) {
    throw new Error(`Ephemeral registration failed (${res.status}): ${JSON.stringify(res.data)}`);
  }

  return {
    ...identity,
    id: res.data.data.user?.id,
    token: res.data.data.token,
  };
}

export async function cleanupEphemeralAccount(apiBase, token) {
  if (!token) return;
  try {
    const petsRes = await axios.get(`${apiBase}/pets`, {
      headers: { Authorization: `Bearer ${token}` },
      validateStatus: () => true,
    });
    const pets = petsRes.data?.data?.pets || petsRes.data?.data || [];
    for (const pet of Array.isArray(pets) ? pets : []) {
      if (pet?.id) {
        await axios.delete(`${apiBase}/pets/${pet.id}`, {
          headers: { Authorization: `Bearer ${token}` },
          validateStatus: () => true,
        });
      }
    }
    await axios.post(`${apiBase}/auth/logout`, {}, {
      headers: { Authorization: `Bearer ${token}` },
      validateStatus: () => true,
    });
  } catch {
    // Best-effort cleanup for non-destructive test isolation
  }
}

export function getKolkataDates() {
  const now = new Date();
  const fmtDate = (d) =>
    new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata', year: 'numeric', month: '2-digit', day: '2-digit' }).format(d);
  const tomorrow = new Date(now.getTime() + 86400000);
  const yesterday = new Date(now.getTime() - 86400000);
  const plus2 = new Date(now.getTime() + 2 * 86400000);
  return {
    today: fmtDate(now),
    tomorrow: fmtDate(tomorrow),
    yesterday: fmtDate(yesterday),
    inTwoDays: fmtDate(plus2),
  };
}
