import { defineConfig } from '@playwright/test';
import path from 'path';
import fs from 'fs';

const webUrl = process.env.PETCARE_WEB_URL || 'http://localhost:5173';
const hasChrome = fs.existsSync('C:/Program Files/Google/Chrome/Application/chrome.exe');
const hasEdge = fs.existsSync('C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe');

export default defineConfig({
  testDir: path.resolve(process.cwd(), 'website/tests'),
  testMatch: '**/*.spec.mjs',
  timeout: 45000,
  expect: { timeout: 10000 },
  retries: 0,
  workers: 1,
  outputDir: path.resolve(process.cwd(), 'website/reports/artifacts'),
  reporter: [
    ['list'],
    ['json', { outputFile: path.resolve(process.cwd(), 'website/reports/playwright-raw.json') }],
    ['junit', { outputFile: path.resolve(process.cwd(), 'website/reports/playwright-junit.xml') }],
    ['html', { outputFolder: path.resolve(process.cwd(), 'website/reports/playwright-html'), open: 'never' }],
  ],
  use: {
    baseURL: webUrl,
    headless: true,
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
    viewport: { width: 1366, height: 860 },
    ...(process.env.CI ? {} : hasChrome ? { channel: 'chrome' } : hasEdge ? { channel: 'msedge' } : {}),
  },
});
