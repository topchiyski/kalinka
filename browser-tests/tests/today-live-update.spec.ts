// Today's next item in a real browser: a learner's run lands in the event log, and the open page moves on to the
// next exercise by itself. The item is found by the lesson title read from the lesson file, the words a learner sees.
import { expect, test } from "../support/fixtures.ts";
import { appendRunThatCatchesEveryBug } from "../support/learner-run.ts";
import { lessonTitle } from "../support/product-words.ts";

const pageMarker = "kalinka-browser-test-marker";
// Lesson 01's one exercise and its visible planted bugs, as the planted-bug catalog lists them.
const firstExercise = {
  item: "rest-assured/01-first-request/exercise-1",
  visibleBugs: ["lesson-01-missing-200-empty", "lesson-01-missing-500", "lesson-01-missing-204"],
};

test("TEST-CONDITION-CONTRACT-06 Today's next item moves on when a run lands, with no reload", async ({
  page,
  kalinkaServer,
}) => {
  const firstLesson = page.getByRole("main").getByText(lessonTitle("01-first-request.md"), { exact: true });
  const secondLesson = page.getByRole("main").getByText(lessonTitle("02-response-bodies.md"), { exact: true });
  let nextItemRequests = 0;
  page.on("request", (request) => {
    if (request.method() === "GET" && new URL(request.url()).pathname === "/today/next-item") {
      nextItemRequests += 1;
    }
  });

  await page.goto("/today");
  await expect(firstLesson).toBeVisible();
  await page.evaluate((marker) => document.body.setAttribute("data-browser-test", marker), pageMarker);
  const requestsBeforeTheRun = nextItemRequests;

  await appendRunThatCatchesEveryBug(kalinkaServer.home, firstExercise);

  await expect(secondLesson).toBeVisible();
  await expect(firstLesson).toBeHidden();
  await expect(page.locator("body"), "the page was not reloaded").toHaveAttribute("data-browser-test", pageMarker);
  expect(nextItemRequests, "the page asked the server for the next item again").toBeGreaterThan(requestsBeforeTheRun);
});
