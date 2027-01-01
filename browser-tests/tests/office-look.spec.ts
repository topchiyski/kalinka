// The look of the four built pages in a real browser: the colors the page really shows, the contrast of every text on
// what lies behind it, a button that looks off while it is off, and no sideways scroll on a narrow window. It compares
// no pictures: the system's own font differs from one system to the next. Those it saves are for a person to judge.
import path from "node:path";
import type { Locator, Page } from "@playwright/test";
import { expect, test } from "../support/fixtures.ts";
import { testResultsFolder } from "../support/kalinka-server.ts";
import { appendRun } from "../support/learner-run.ts";
import { lessonTitle, message } from "../support/product-words.ts";

const pictureFolder = path.join(testResultsFolder, "office-look");
// The least contrast of text on its back that WCAG 2.2 asks for at level AA.
const leastContrast = 4.5;
const pictureWidths = [1280, 640];
const narrowestWidth = 320;
const colors = {
  page: "rgb(247, 248, 250)",
  card: "rgb(255, 255, 255)",
  mainButton: "rgb(29, 36, 51)",
  claimLine: "rgb(168, 18, 42)",
};

const pages = [
  { name: "today", open: openToday, card: ".next-item" },
  { name: "lessons", open: openLessons, card: ".lessons" },
  { name: "lesson", open: openFirstLesson, card: ".lesson-page .exercise" },
  { name: "results", open: openResultsWithEveryState, card: ".result" },
];

for (const { name, open, card } of pages) {
  test(`the ${name} page has the office look`, async ({ page, kalinkaServer }) => {
    await open(page, kalinkaServer.home);

    await expect(page.locator("body"), "the back of the page").toHaveCSS("background-color", colors.page);
    await expect(page.locator(card).first(), "the back of a card").toHaveCSS("background-color", colors.card);
    await expect(page.locator("body"), "the font").toHaveCSS("font-family", /^"?Inter"?,/);
    expect(await textsOfTooLittleContrast(page), "every text that shows, with its color, its back and the contrast")
      .toEqual([]);
    for (const width of [...pictureWidths, narrowestWidth]) {
      await page.setViewportSize({ width, height: 800 });
      expect(await sidewaysScroll(page), `pixels the page is wider than a window of ${width}`).toBe(0);
    }
    for (const width of pictureWidths) {
      await savePicture(page, `${name}-${width}`);
    }
  });
}

test("the claim and the main button have the office colors", async ({ page }) => {
  await openFirstLesson(page);

  await expect(page.locator(".claim")).toHaveCSS("border-top-color", colors.claimLine);
  await expect(openButton(page)).toHaveCSS("background-color", colors.mainButton);
});

test("the Open in IDE button looks off while it is off", async ({ page }) => {
  await openFirstLesson(page);
  const button = openButton(page);
  const lookWhenOn = await lookOf(button);

  await button.evaluate((element: HTMLButtonElement) => {
    element.disabled = true;
  });

  const lookWhenOff = await lookOf(button);
  expect(lookWhenOff.back, "the back of the button").not.toBe(lookWhenOn.back);
  expect(lookWhenOff.text, "the text of the button").not.toBe(lookWhenOn.text);
  expect(await textsOfTooLittleContrast(page), "the text of a button that is off can still be read").toEqual([]);
});

async function openToday(page: Page): Promise<void> {
  await page.goto("/today");
  await expect(page.locator(".next-item")).toBeVisible();
}

async function openLessons(page: Page): Promise<void> {
  await page.goto("/lessons");
  await expect(page.locator(".lessons")).toBeVisible();
}

/** Lesson 01 with the help under its button open, so the words of the help are checked too. */
async function openFirstLesson(page: Page): Promise<void> {
  await openLessons(page);
  await page.getByRole("link", { name: lessonTitle("01-first-request.md"), exact: true }).click();
  await expect(openButton(page)).toBeVisible();
  await page.getByText(message("open.help"), { exact: true }).click();
  await expect(page.getByText(message("open.help.paste"), { exact: true })).toBeVisible();
}

/** Results with a run in every state a run can have, and a planted bug with every verdict. */
async function openResultsWithEveryState(page: Page, home: string): Promise<void> {
  const lesson = "rest-assured/01-first-request";
  await appendRun(home, {
    item: `${lesson}/exercise-1`,
    status: "FAILED",
    bugs: [
      { id: "lesson-01-missing-200-empty", verdict: "CAUGHT", hidden: false },
      { id: "lesson-01-missing-500", verdict: "ESCAPED", hidden: false, hint: "Which status is it?" },
      { id: "lesson-01-missing-204", verdict: "ERRORED", hidden: false },
      { id: "lesson-01-hidden", verdict: "ESCAPED", hidden: true },
    ],
  });
  await appendRun(home, { item: `${lesson}/red-test-1`, status: "ABORTED", bugs: [] });
  await appendRun(home, { item: "rest-assured/02-response-bodies/exercise-1", status: "FAILED", bugs: [] });
  await page.goto("/results");
  await expect(page.locator(".result")).toHaveCount(3);
}

function openButton(page: Page): Locator {
  return page.getByRole("button", { name: message("open.button"), exact: true }).first();
}

async function lookOf(element: Locator): Promise<{ back: string; text: string }> {
  return element.evaluate((shown) => {
    const style = getComputedStyle(shown);
    return { back: style.backgroundColor, text: style.color };
  });
}

async function sidewaysScroll(page: Page): Promise<number> {
  return page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
}

/** Saves the whole page as a picture, without the development profile's line, which a learner never sees. */
async function savePicture(page: Page, name: string): Promise<void> {
  const file = path.join(pictureFolder, `${name}.png`);
  await page.setViewportSize({ width: Number(name.split("-").at(-1)), height: 800 });
  await page.screenshot({ path: file, fullPage: true, style: ".dev-banner { display: none; }" });
  await test.info().attach(name, { path: file, contentType: "image/png" });
}

/**
 * Every text that shows whose contrast with the first solid back behind it is below the least contrast. The pairs come
 * from the browser, so a rule that brings a new pair is checked without a change here.
 */
async function textsOfTooLittleContrast(page: Page): Promise<string[]> {
  return page.evaluate((least) => {
    const channels = (color: string) => (color.match(/[\d.]+/g) ?? []).map(Number);
    const luminance = (color: string) => {
      const [red = 0, green = 0, blue = 0] = channels(color).map((channel) => {
        const share = channel / 255;
        return share <= 0.04045 ? share / 12.92 : ((share + 0.055) / 1.055) ** 2.4;
      });
      return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
    };
    const isSolid = (color: string) => (channels(color)[3] ?? 1) === 1;
    const backBehind = (element: Element): string => {
      for (let behind: Element | null = element; behind !== null; behind = behind.parentElement) {
        const back = getComputedStyle(behind).backgroundColor;
        if (isSolid(back)) {
          return back;
        }
      }
      return "rgb(255, 255, 255)";
    };

    const tooLittle: string[] = [];
    const texts = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    let textsRead = 0;
    while (texts.nextNode()) {
      const words = texts.currentNode.textContent?.trim() ?? "";
      const element = texts.currentNode.parentElement;
      if (words === "" || element === null || !element.checkVisibility()) {
        continue;
      }
      textsRead += 1;
      const color = getComputedStyle(element).color;
      const back = backBehind(element);
      const lights = [luminance(color), luminance(back)];
      const contrast = (Math.max(...lights) + 0.05) / (Math.min(...lights) + 0.05);
      if (contrast < least) {
        tooLittle.push(`"${words}": ${color} on ${back}, ${contrast.toFixed(2)}`);
      }
    }
    return textsRead > 0 ? tooLittle : ["no text was found on the page"];
  }, leastContrast);
}
