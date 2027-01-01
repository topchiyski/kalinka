// One project, Chromium's headless shell unless a test file asks for full Chromium, one test at a time: each test
// starts its own Kalinka server, and a browser test that needs a second try to pass hides a real race, so nothing is
// retried (TEST-DECISION-04).
import { defineConfig, devices } from "@playwright/test";

export default defineConfig({
  testDir: "tests",
  // The runner empties its output folder at the start of a run; the server homes and records sit beside it, under
  // test-results/, so the stop-servers script can still find a server a crashed run left behind.
  outputDir: "test-results/output",
  fullyParallel: false,
  workers: 1,
  retries: 0,
  forbidOnly: true,
  // A server start is inside each test's time, so no run can hang.
  timeout: 90_000,
  globalTimeout: 20 * 60_000,
  expect: { timeout: 15_000 },
  reporter: [["list"], ["html", { open: "never", outputFolder: "playwright-report" }]],
  use: { trace: "retain-on-failure" },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
});
