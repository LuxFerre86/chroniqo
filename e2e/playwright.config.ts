import { defineConfig, devices } from '@playwright/test';

/**
 * Playwright configuration for the DEV-3 smoke suite.
 *
 * The suite runs against the production artifact (Docker image) started by
 * `docker-compose.e2e.yaml`; Playwright never starts the server itself — the
 * npm scripts (and the CI job) wait for the app's readiness endpoint first.
 *
 * Flake rules (backlog DEV-3):
 * - the browser runs in UTC (`timezoneId`), matching the app container's TZ,
 *   so "today" is identical in the browser and in the backend;
 * - expectations are computed from the seeded data (see `seed.sql`), never
 *   hardcoded against wall-clock values;
 * - no push/notification checks, only the deterministic core flows.
 */
export default defineConfig({
  testDir: './tests',
  timeout: 60_000,
  expect: { timeout: 10_000 },
  // One seeded user per spec makes every spec independent, so parallel
  // workers are safe; a failing spec cannot cascade into the others.
  fullyParallel: true,
  retries: process.env.CI ? 1 : 0,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:18080',
    timezoneId: 'UTC',
    locale: 'en-GB',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
