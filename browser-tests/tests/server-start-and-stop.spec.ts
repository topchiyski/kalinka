// The header's server state texts in a real browser. The second test is the first half of the start-from-IDE
// journey and of the server state condition in the frontend test design: it takes their IDs, and its file takes
// the names the pending ledger lists for them, when the other half (starting the server again) is built.
import path from "node:path";
import { expect, test } from "../support/fixtures.ts";
import { message, messageBeforeArgument } from "../support/product-words.ts";

const pageMarker = "kalinka-browser-test-marker";

test("TEST-CONDITION-FRONTEND-13 the header reads the running text while the server answers", async ({
  page,
  kalinkaServer,
}) => {
  await page.goto("/today");

  await expect(page.getByText(message("server.running"), { exact: true })).toBeVisible();
  await expect(page.getByText(message("server.stopped"), { exact: true })).toBeHidden();
  const banner = page.getByText(messageBeforeArgument("dev.profile"));
  await expect(banner, "the development profile banner names this test's own home").toContainText(
    path.basename(kalinkaServer.home),
  );
});

test("after the server stops, the header shows the stopped text without a reload", async ({ page, kalinkaServer }) => {
  await page.goto("/today");
  await expect(page.getByText(message("server.running"), { exact: true })).toBeVisible();
  await page.evaluate((marker) => document.body.setAttribute("data-browser-test", marker), pageMarker);

  await kalinkaServer.stop();

  await expect(page.getByText(message("server.stopped"), { exact: true })).toBeVisible();
  await expect(page.getByText(message("server.running"), { exact: true })).toBeHidden();
  await expect(page.locator("body"), "the page was not reloaded").toHaveAttribute("data-browser-test", pageMarker);
});
