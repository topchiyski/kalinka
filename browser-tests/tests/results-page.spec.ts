// Results in a real browser: the start address opens Today, a learner's run shows on the open Results page by itself,
// and the page says so when it can no longer be live.
import type { Page } from "@playwright/test";
import { expect, test } from "../support/fixtures.ts";
import { appendRun } from "../support/learner-run.ts";
import { lessonTitle, message } from "../support/product-words.ts";

const firstExercise = "rest-assured/01-first-request/exercise-1";
const hint = "Which status does an unknown book get?";

test("the start address opens Today, and Today leads to Results", async ({ page }) => {
  await page.goto("/");

  await expect(page.getByRole("heading", { name: message("today.title"), exact: true })).toBeVisible();
  await page.getByRole("navigation").getByRole("link", { name: message("menu.results"), exact: true }).click();
  await expect(page.getByRole("heading", { name: message("results.title"), exact: true })).toBeVisible();
  await expect(page.getByText(message("results.empty"), { exact: true })).toBeVisible();
});

test("a run shows on the open Results page by itself, each planted bug with its verdict", async ({
  page,
  kalinkaServer,
}) => {
  await page.goto("/results");
  await expect(page.getByText(message("results.empty"), { exact: true })).toBeVisible();
  await page.evaluate(() => document.body.setAttribute("data-browser-test", "not reloaded"));

  await appendRun(kalinkaServer.home, {
    item: firstExercise,
    status: "FAILED",
    bugs: [
      { id: "bug-caught", verdict: "CAUGHT", hidden: false },
      { id: "bug-escaped", verdict: "ESCAPED", hidden: false, hint },
      { id: "bug-errored", verdict: "ERRORED", hidden: false },
      { id: "bug-hidden", verdict: "ESCAPED", hidden: true },
    ],
  });

  await expect(page.getByRole("link", { name: lessonTitle("01-first-request.md"), exact: true })).toBeVisible();
  await expect(row(page, "bug-caught")).toContainText(message("verdict.caught"));
  await expect(row(page, "bug-escaped")).toContainText(message("verdict.escaped"));
  await expect(row(page, "bug-escaped")).toContainText(hint);
  await expect(row(page, "bug-errored")).toContainText(message("verdict.errored"));
  await expect(row(page, "bug-hidden")).toContainText(message("results.hidden"));
  await expect(page.locator("body"), "the page was not reloaded").toHaveAttribute("data-browser-test", "not reloaded");
});

test("TEST-CONDITION-CONTRACT-17 Results are marked stale when the server stops", async ({ page, kalinkaServer }) => {
  await openLiveResults(page);

  await kalinkaServer.stop();

  await expectStale(page);
  await expect(page.getByText(message("server.stopped"), { exact: true })).toBeVisible();
});

test("TEST-CONDITION-CONTRACT-17 Results are marked stale while the live stream is down", async ({ page }) => {
  await page.route("**/api/stream", (stream) => stream.abort());

  await page.goto("/results");

  await expectStale(page);
  await expect(page.getByText(message("server.running"), { exact: true }), "the server still answers").toBeVisible();
});

async function openLiveResults(page: Page): Promise<void> {
  await page.goto("/results");
  await expect(page.getByText(message("results.live"), { exact: true })).toBeVisible();
  await expect(page.getByText(message("results.stale"), { exact: true })).toBeHidden();
}

async function expectStale(page: Page): Promise<void> {
  await expect(page.getByText(message("results.stale"), { exact: true })).toBeVisible();
  await expect(page.getByText(message("results.live"), { exact: true })).toBeHidden();
}

function row(page: Page, bug: string) {
  return page.getByRole("listitem").filter({ has: page.getByText(bug, { exact: true }) });
}
