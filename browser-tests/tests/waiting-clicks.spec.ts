// A page keeps one live connection to the server, and a browser opens at most six to one server. A left page that the
// browser keeps for the Back button, or a tab nobody looks at, must not hold one, or the next click waits for it. The
// headless shell never keeps a left page, so this file runs the full Chromium with its Back cache on.
import type { Page } from "@playwright/test";
import { expect, test } from "../support/fixtures.ts";
import { appendRunThatCatchesEveryBug } from "../support/learner-run.ts";
import { lessonTitle, message } from "../support/product-words.ts";

test.use({ channel: "chromium", launchOptions: { ignoreDefaultArgs: ["--disable-back-forward-cache"] } });

const pageMarker = "kalinka-browser-test-marker";
const streamPath = "/api/stream";
// The fault waits about a minute and a good click a few milliseconds, so ten seconds tells them apart anywhere.
const longestWaitMilliseconds = 10_000;
// Above the config's limit, so that a click that waits a minute still ends with its number.
const testLimitMilliseconds = 180_000;
// The one exercise of lessons 01 and 02 and its visible planted bugs, as the planted-bug catalog lists them.
const firstExercise = {
  item: "rest-assured/01-first-request/exercise-1",
  visibleBugs: ["lesson-01-missing-200-empty", "lesson-01-missing-500", "lesson-01-missing-204"],
};
const secondExercise = {
  item: "rest-assured/02-response-bodies/exercise-1",
  visibleBugs: ["lesson-02-isbn-dropped", "lesson-02-stock-as-string", "lesson-02-author-from-other-book"],
};

test("a click after seven pages in one tab does not wait", async ({ page }) => {
  test.setTimeout(testLimitMilliseconds);
  await untilLive(page, () => page.goto("/today"));
  await page.evaluate((marker) => document.body.setAttribute("data-browser-test", marker), pageMarker);
  await clickInMenu(page, "menu.lessons");
  // A page the browser kept comes back without a load event.
  await page.goBack({ waitUntil: "commit" });
  await expect(page.locator("body"), "control: the browser kept the left page and brought it back")
    .toHaveAttribute("data-browser-test", pageMarker);

  const waits: number[] = [];
  for (const menuEntry of ["menu.lessons", "menu.today", "menu.lessons", "menu.today", "menu.lessons", "menu.today",
    "menu.lessons", "menu.today"]) {
    await clickInMenu(page, menuEntry);
    waits.push(await millisecondsToTheFirstByte(page));
  }

  expect(Math.max(...waits), `the longest wait of a click, all in milliseconds: ${waits.join(", ")}`)
    .toBeLessThan(longestWaitMilliseconds);
});

test("a seventh tab opens while six tabs are in the background", async ({ page, context }) => {
  await untilLive(page, () => page.goto("/today"));
  await becomes(page, "hidden");
  for (let tabNumber = 2; tabNumber <= 6; tabNumber++) {
    const tab = await context.newPage();
    await untilLive(tab, () => tab.goto("/today"));
    await becomes(tab, "hidden");
  }

  const seventhTab = await context.newPage();
  await untilLive(seventhTab, () => seventhTab.goto("/lessons", { timeout: longestWaitMilliseconds }));
});

test("a background tab shows the runs that landed meanwhile when it comes to the front", async ({
  page,
  request,
  kalinkaServer,
}) => {
  const nextLesson = (lessonFileName: string) =>
    page.getByRole("main").getByText(lessonTitle(lessonFileName), { exact: true });
  // Without this wait the run could reach the page over its new connection, and the test would prove nothing.
  const untilTheServerNamesNext = (item: string) =>
    expect.poll(async () => (await request.get("/today/next-item")).text()).toContain(`data-item="${item}"`);
  await page.addInitScript(pretendVisibility, "hidden" as const);
  await page.goto("/today");
  await expect(nextLesson("01-first-request.md")).toBeVisible();

  await appendRunThatCatchesEveryBug(kalinkaServer.home, firstExercise);
  await untilTheServerNamesNext(secondExercise.item);
  await becomes(page, "visible");
  await expect(nextLesson("02-response-bodies.md"), "after it was opened in the background").toBeVisible();

  await becomes(page, "hidden");
  await appendRunThatCatchesEveryBug(kalinkaServer.home, secondExercise);
  await untilTheServerNamesNext("rest-assured/03-collections-and-pagination/exercise-1");
  await becomes(page, "visible");
  await expect(nextLesson("03-collections-and-pagination.md"), "after it went to the background").toBeVisible();
});

test("a page never holds two live connections", async ({ page }) => {
  let streamRequests = 0;
  page.on("request", (request) => {
    streamRequests += isStream(request.url()) ? 1 : 0;
  });
  await page.clock.install();
  // The browser gives up on a stream that is refused, so the page sets its own timer to open a new one.
  await page.route(`**${streamPath}`, (route) => route.fulfill({ status: 503 }), { times: 1 });
  await page.goto("/today");
  await expect(page.locator("[data-server-state=reconnecting]")).toBeVisible();

  await becomes(page, "hidden");
  await untilLive(page, () => becomes(page, "visible"));
  await page.clock.runFor("00:10");
  await page.evaluate(() => fetch("/actuator/health"));

  expect(streamRequests, "the refused stream and the one that followed it").toBe(2);
});

/** Presses a link of the menu and waits until the page it leads to is live. */
async function clickInMenu(page: Page, menuEntry: string): Promise<void> {
  await untilLive(page, () => page.getByRole("link", { name: message(menuEntry), exact: true }).click());
}

/** Does the step and waits until the page's live connection has opened after it. */
async function untilLive(page: Page, step: () => Promise<unknown>): Promise<void> {
  const opened = page.waitForResponse((response) => isStream(response.url()) && response.ok());
  await Promise.all([opened, step()]);
}

function isStream(address: string): boolean {
  return new URL(address).pathname === streamPath;
}

/** The time from the click to the first byte of the page now shown, as the browser measured it. */
async function millisecondsToTheFirstByte(page: Page): Promise<number> {
  return page.evaluate(() => {
    const [navigation] = performance.getEntriesByType("navigation") as PerformanceNavigationTiming[];
    return Math.round(navigation?.responseStart ?? Number.POSITIVE_INFINITY);
  });
}

/** Tells the page it went to the background or to the front, since Playwright shows every tab as in front. */
async function becomes(page: Page, visibility: DocumentVisibilityState): Promise<void> {
  await page.evaluate(pretendVisibility, visibility);
}

/** Runs inside the page: what the browser itself does when the learner turns to another tab or back. */
function pretendVisibility(visibility: DocumentVisibilityState): void {
  Object.defineProperty(document, "visibilityState", { configurable: true, get: () => visibility });
  document.dispatchEvent(new Event("visibilitychange"));
}
