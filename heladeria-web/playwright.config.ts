import { defineConfig, devices } from "@playwright/test";
import { BASE_URL } from "./e2e/support/entorno";

/**
 * End-to-end tests (plan_pruebas.md). They run against the isolated stack of docker-compose.e2e.yml:
 *   npm run e2e:stack   # builds and starts it with a fresh database
 *   npm run e2e         # runs the tests
 *   npm run e2e:down    # stops it
 * E2E_BASE_URL / E2E_API_URL point them at another deployment (never production: they sell and close the till).
 */
export default defineConfig({
  testDir: "./e2e",
  globalSetup: "./e2e/global-setup.ts",
  // One worker: the flows share one database (open till, stock, queue), as in the shop.
  workers: 1,
  fullyParallel: false,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  timeout: 60_000,
  expect: { timeout: 10_000 },
  reporter: [["list"], ["html", { open: "never" }]],
  use: {
    baseURL: BASE_URL,
    locale: "es-AR",
    timezoneId: "America/Argentina/Buenos_Aires",
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
    video: "retain-on-failure",
  },
  projects: [
    { name: "setup", testMatch: /auth\.setup\.ts/ },
    {
      name: "chromium",
      use: { ...devices["Desktop Chrome"], viewport: { width: 1440, height: 900 } },
      dependencies: ["setup"],
    },
  ],
});
