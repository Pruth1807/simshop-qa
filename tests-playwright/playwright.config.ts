import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: 'specs',
  globalSetup: './support/restock.ts',
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  // No retries: a test that passes only sometimes should be seen and fixed.
  retries: 0,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env.BASE_URL ?? 'http://localhost:8080',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    launchOptions: { executablePath: process.env.CHROME_PATH },
  },
  projects: [
    { name: 'chromium', use: devices['Desktop Chrome'] },
    { name: 'mobile', use: devices['Pixel 7'] },
    // The remaining tests are about the app's own logic, so one engine is enough for them.
    { name: 'firefox', use: devices['Desktop Firefox'], grep: /@browsers/ },
    { name: 'webkit', use: devices['Desktop Safari'], grep: /@browsers/ },
  ],
});
