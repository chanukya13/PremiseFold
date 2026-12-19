import { defineConfig } from '@playwright/test'
const url = 'http://127.0.0.1:4173'
export default defineConfig({
  testDir: './e2e',
  workers: 1,
  timeout: 45000,
  use: {
    baseURL: url,
    launchOptions: { executablePath: process.env.CHROMIUM_PATH, args: ['--disable-dev-shm-usage'] },
    reducedMotion: 'reduce',
  },
  webServer: { command: 'npm run preview', url, timeout: 60000, reuseExistingServer: false },
})
