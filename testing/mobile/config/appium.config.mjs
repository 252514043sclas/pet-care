import path from 'path';
import { loadTestingEnv } from '../../test-data/fixtures.mjs';

export function buildAppiumCapabilities(overrides = {}) {
  const env = loadTestingEnv();
  const apkFullPath = path.resolve(process.cwd(), env.apkPath);
  return {
    platformName: 'Android',
    'appium:automationName': 'UiAutomator2',
    'appium:deviceName': env.deviceName,
    'appium:app': apkFullPath,
    'appium:appPackage': 'com.kavya.petcare',
    'appium:appActivity': 'com.kavya.petcare.SplashActivity',
    'appium:noReset': false,
    'appium:autoGrantPermissions': false,
    'appium:newCommandTimeout': 180,
    ...overrides,
  };
}

export function getAppiumConnectionOptions() {
  const env = loadTestingEnv();
  const url = new URL(env.appiumUrl);
  return {
    hostname: url.hostname,
    port: Number(url.port || 4723),
    path: url.pathname || '/',
    logLevel: 'error',
    capabilities: buildAppiumCapabilities(),
  };
}
