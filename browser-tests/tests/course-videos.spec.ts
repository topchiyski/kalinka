// The question about the course videos in a real browser: Today asks once with a ticked box, an empty box is respected
// and remembered, and a download that fails says so and leaves the lessons alone. The server of a browser test has no
// way out to the internet, so a ticked box always ends in the failed download here and never asks GitHub.
import path from "node:path";
import type { Locator, Page } from "@playwright/test";
import { expect, test } from "../support/fixtures.ts";
import { testResultsFolder } from "../support/kalinka-server.ts";
import { exampleClip, lessonOneWithClips, putVideos, theoryClip } from "../support/lesson-clips.ts";
import { message, messageBeforeArgument } from "../support/product-words.ts";

const clips = [theoryClip, exampleClip];
const pictureFolder = path.join(testResultsFolder, "course-videos");

test.use({ lessonsFrom: async ({}, use) => use(lessonOneWithClips(clips)) });

test("Today asks once, with the box ticked", async ({ page }) => {
  await page.goto("/today");

  await expect(box(page)).toBeChecked();
  await expect(box(page), "the box says what GitHub sees").toHaveAccessibleDescription(message("videos.note"));
  await expect(page.locator(".next-item"), "the next exercise is there too").toBeVisible();
});

test("an empty box fetches nothing and is remembered", async ({ page }) => {
  await page.goto("/today");
  await box(page).uncheck();
  await press(page, "videos.continue");
  await expect(page.getByText(message("videos.later"))).toBeVisible();

  await page.reload();

  await expect(page.locator(".next-item")).toBeVisible();
  await expect(box(page), "Today asks once").toHaveCount(0);
});

test("Lessons offers the videos after a no", async ({ page }) => {
  await page.goto("/today");
  await box(page).uncheck();
  await press(page, "videos.continue");
  await expect(page.getByText(message("videos.later"))).toBeVisible();

  await page.goto("/lessons");

  await expect(offer(page)).toBeVisible();
});

test("a download that fails says so and offers another try", async ({ page }) => {
  await page.goto("/today");

  await press(page, "videos.continue");

  await expect(page.getByText(messageBeforeArgument("videos.failed"))).toBeVisible();
  await expect(page.getByRole("button", { name: message("videos.again") })).toBeVisible();
  await expect(page.locator(".next-item"), "the next exercise stays").toBeVisible();
});

test("the keyboard alone answers the question", async ({ page }) => {
  await page.goto("/today");

  await box(page).focus();
  await page.keyboard.press("Space");
  await page.keyboard.press("Tab");
  await page.keyboard.press("Enter");

  await expect(page.getByText(message("videos.later"))).toBeVisible();
});

test("with every video here no page says a word about them", async ({ page, kalinkaServer }) => {
  putVideos(kalinkaServer.home, clips);

  for (const address of ["/today", "/lessons", "/lessons/rest-assured/01-first-request"]) {
    await page.goto(address);
    await expect(page.locator("#videos"), address).toHaveText("");
  }
});

test("two clips of one length have buttons with names of their own", async ({ page, kalinkaServer }) => {
  putVideos(kalinkaServer.home, clips);
  await page.goto("/lessons/rest-assured/01-first-request");

  const buttons = page.locator(".clip-box > summary");

  await expect(buttons, "the theory's clip and the example's").toHaveCount(2);
  await expect(buttons.first()).toHaveAccessibleName(clipButton("clip.step.theory"));
  await expect(buttons.last()).toHaveAccessibleName(clipButton("clip.step.example"));
});

test("the question and the offer fit a narrow window", async ({ page }) => {
  for (const [name, address] of [["today", "/today"], ["lessons", "/lessons"]] as const) {
    await page.goto(address);
    await page.waitForLoadState("networkidle");
    for (const width of [1280, 640, 320]) {
      await page.setViewportSize({ width, height: 800 });
      expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth),
        `pixels ${address} is wider than a window of ${width}`).toBe(0);
      await page.screenshot({ path: path.join(pictureFolder, `${name}-${width}.png`), fullPage: true,
        style: ".dev-banner { display: none; }" });
    }
  }
});

/** The words of a clip's button, then the name of its step. */
function clipButton(step: string): RegExp {
  return new RegExp(`^${messageBeforeArgument("clip.watch")}.* ${message(step)}$`);
}

function box(page: Page): Locator {
  return page.getByRole("checkbox", { name: messageBeforeArgument("videos.question") });
}

function offer(page: Page): Locator {
  return page.getByRole("button", { name: messageBeforeArgument("videos.offer") });
}

async function press(page: Page, key: string): Promise<void> {
  await page.getByRole("button", { name: message(key) }).click();
}
