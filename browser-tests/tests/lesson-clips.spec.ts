// The clips of a lesson page in a real browser: a press starts a clip with its captions on, a second press or another
// clip stops it, and a clip the browser cannot play shows its words instead.
import path from "node:path";
import type { Locator, Page } from "@playwright/test";
import { expect, test } from "../support/fixtures.ts";
import { testResultsFolder } from "../support/kalinka-server.ts";
import {
  clipSeconds, exampleClip, lessonOneWithClips, putVideos, theoryClip, unplayableClip,
} from "../support/lesson-clips.ts";
import { message } from "../support/product-words.ts";

const clips = [unplayableClip, theoryClip, exampleClip];
const pictureFolder = path.join(testResultsFolder, "lesson-clips");

test.use({ lessonsFrom: async ({}, use) => use(lessonOneWithClips(clips)) });

test.beforeEach(async ({ page, kalinkaServer }) => {
  putVideos(kalinkaServer.home, clips);
  await page.goto("/lessons/rest-assured/01-first-request");
});

test("the page asks for no video before the learner does", async ({ page }) => {
  const videoRequests: string[] = [];
  page.on("request", (request) => {
    if (request.url().endsWith(".mp4")) {
      videoRequests.push(request.url());
    }
  });
  await page.reload({ waitUntil: "networkidle" });

  expect(videoRequests, "videos asked for while no clip was opened").toEqual([]);
  await expect(page.locator("video:visible"), "players that show").toHaveCount(0);
});

test("a press on the button plays the clip", async ({ page }) => {
  const theory = stepOf(page, "theory");

  await button(theory, "clip.watch").click();

  await expect(theory.locator("video")).toBeVisible();
  await expect.poll(() => secondsPlayed(theory), "seconds the clip has played").toBeGreaterThan(0);
});

test("the captions show from the start", async ({ page }) => {
  const theory = stepOf(page, "theory");

  await button(theory, "clip.watch").click();

  await expect.poll(() => captionThatShows(theory), "the caption over the picture").toBe(theoryClip.words);
});

test("closing a clip stops it", async ({ page }) => {
  const theory = stepOf(page, "theory");
  await button(theory, "clip.watch").click();
  await expect.poll(() => isPaused(theory), "control: the clip is playing").toBe(false);

  await button(theory, "clip.close").click();

  await expect(theory.locator("video")).toBeHidden();
  await expect.poll(() => isPaused(theory), "a closed clip is silent").toBe(true);
});

test("opening a clip closes the one before it", async ({ page }) => {
  const theory = stepOf(page, "theory");
  const example = stepOf(page, "example");
  await button(theory, "clip.watch").click();

  await button(example, "clip.watch").click();

  await expect(example.locator("video")).toBeVisible();
  await expect(theory.locator("video"), "one clip open at a time").toBeHidden();
  await expect.poll(() => isPaused(theory), "the clip before is silent").toBe(true);
});

test("the words of a clip show on request", async ({ page }) => {
  const theory = stepOf(page, "theory");
  await button(theory, "clip.watch").click();
  await expect(theory.getByText(theoryClip.words), "the words wait for the learner").toBeHidden();

  await button(theory, "clip.read").click();

  await expect(theory.getByText(theoryClip.words)).toBeVisible();
});

test("a clip the browser cannot play shows its words", async ({ page }) => {
  const realIncident = stepOf(page, "real-incident");

  await button(realIncident, "clip.watch").click();

  await expect(realIncident.getByText(message("clip.failed"))).toBeVisible();
  await expect(realIncident.getByText(unplayableClip.words)).toBeVisible();
});

test("the keyboard alone opens a clip", async ({ page }) => {
  const theory = stepOf(page, "theory");

  await button(theory, "clip.watch").focus();
  await page.keyboard.press("Enter");

  await expect(theory.locator("video")).toBeVisible();
});

test("a clip fits a narrow window", async ({ page }) => {
  const theory = stepOf(page, "theory");
  await button(theory, "clip.watch").click();
  await button(theory, "clip.read").click();

  for (const width of [1280, 640, 320]) {
    await page.setViewportSize({ width, height: 800 });
    expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth),
      `pixels the page is wider than a window of ${width}`).toBe(0);
    await page.screenshot({ path: path.join(pictureFolder, `lesson-${width}.png`), fullPage: true,
      style: ".dev-banner { display: none; }" });
  }
});

function stepOf(page: Page, step: string): Locator {
  return page.locator(".clip").filter({ has: page.getByRole("heading", { name: message(`clip.step.${step}`) }) });
}

/** The button with the product's words for this key; the clip's length stands where the words have an argument. */
function button(step: Locator, key: string): Locator {
  const words = message(key).replace("{0}", String(clipSeconds));
  return step.locator("summary").filter({ has: step.page().getByText(words) });
}

function secondsPlayed(step: Locator): Promise<number> {
  return step.locator("video").evaluate((video: HTMLVideoElement) => video.currentTime);
}

function isPaused(step: Locator): Promise<boolean> {
  return step.locator("video").evaluate((video: HTMLVideoElement) => video.paused);
}

function captionThatShows(step: Locator): Promise<string | undefined> {
  return step.locator("video").evaluate((video: HTMLVideoElement) => {
    const track = video.textTracks[0];
    const cue = track?.mode === "showing" ? track.activeCues?.[0] : undefined;
    return cue === undefined ? undefined : (cue as VTTCue).text;
  });
}
