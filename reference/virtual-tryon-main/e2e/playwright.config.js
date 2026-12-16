import { defineConfig } from '@playwright/test';
import fs from 'node:fs';

const localChromePath = 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const useLocalChrome = !process.env.CI && process.platform === 'win32' && fs.existsSync(localChromePath);

export default defineConfig({
  testDir: './tests',
  timeout: 60000,
  expect: { timeout: 10000 },
  fullyParallel: false,
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: 'list',
  use: {
    baseURL: 'http://127.0.0.1:5173',
    channel: useLocalChrome ? 'chrome' : undefined,
    headless: true,
    trace: 'on-first-retry'
  },
  webServer: [
    {
      command: 'node start-backend.mjs',
      url: 'http://127.0.0.1:5000/api/health',
      reuseExistingServer: false,
      timeout: 60000
    },
    {
      command: 'npm --prefix ../frontend run preview -- --host 127.0.0.1 --port 5173',
      url: 'http://127.0.0.1:5173',
      reuseExistingServer: false,
      timeout: 30000
    }
  ]
});
