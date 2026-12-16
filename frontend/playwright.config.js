import { defineConfig } from '@playwright/test';

function parseSlowMo(rawValue) {
  if (rawValue === undefined || rawValue === '') {
    return 0;
  }
  const parsed = Number(rawValue);
  if (!Number.isFinite(parsed) || parsed < 0) {
    return 0;
  }
  return Math.floor(parsed);
}

const slowMo = parseSlowMo(process.env.PW_SLOW_MO);

export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 45_000,
  expect: {
    timeout: 10_000,
  },
  use: {
    baseURL: 'http://localhost:5173',
    headless: true,
    launchOptions: {
      slowMo,
    },
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
  },
});
