# Browser tests

Kalinka's own browser tests: Playwright Test with TypeScript, against the pages the Kalinka server builds. They
check what only a real browser can show, such as a page that changes while it is open. Every word and rule of a page
is tested in Java first ([TEST-DECISION-12](../docs/testing/decisions.md#test-decision-12-page-logic-and-words-are-tested-in-java));
this folder stays thin ([TEST-DECISION-10](../docs/testing/decisions.md#test-decision-10-browser-tests-use-playwright-test-with-typescript)).

Learners never need this folder, and never need Node.

## What you need

- Node, the major version in `.nvmrc` (the latest LTS line).
- JDK 25, found through `JAVA_HOME` or on the `PATH`, the same JDK that runs Kalinka.
- The server's jar, built from the repository root:

  ```
  ./mvnw -B -pl academy-server -am package -DskipTests
  ```

## Commands

Run these from the repository root. Install scripts stay off: `.npmrc` turns them off, and each line says so again.

```
npm ci --prefix browser-tests --ignore-scripts
npm --prefix browser-tests run browsers
npm --prefix browser-tests test
```

- `npm ci` installs the exact versions in `package-lock.json`.
- `run browsers` downloads both Chromium builds, the full one and the headless shell, for the pinned Playwright
  version, once per version.
- `test` starts its own Kalinka server for each test and runs the tests in Chromium. The HTML report is written
  to `playwright-report/` and never opens by itself.
- `run test-five-times` runs every test five times in a row, to show a test is stable.
- `run typecheck` checks the TypeScript.
- `run stop-servers` ends a server a stopped run left behind, and only such a server.

## How a test runs

Each test starts the real server from its jar, the same main class the Start Kalinka run setting runs:

- on a free port the system gives, never 8080, so your own Kalinka keeps its port;
- with a new home folder under `test-results/homes/`, so your own progress is never read or written;
- from the repository root, so it reads the course's lessons.

The test waits until the server's health check answers, and ends the server when it is done. A test fails when its
page asks any host other than its own server.

Every word a test expects comes from the product: from `messages.properties` or from a lesson file. No test types a
sentence the page shows.

## What the tests prove

- `tests/lesson-clips.spec.ts`
  - `TEST-CONDITION-FRONTEND-20`, on a copy of lesson 01 with three clips made for the test: nothing loads or plays
    before a press; a press plays the clip with its captions on; closing it or opening another one stops it; its words
    show on request, and by themselves when the browser cannot play the clip.
  - Each run saves a picture of the page with an open clip, 1280, 640 and 320 pixels wide, to
    `test-results/lesson-clips/`. They are for a person to look at and are never compared.
- `tests/course-videos.spec.ts`
  - The question about the course videos on Today, on a copy of lesson 01 with two clips made for the test: it is asked
    once with a ticked box, an empty box is respected and remembered, a download that fails says so and leaves the
    lessons alone, with every video here no page mentions them, and two clips of one length have buttons that a
    screen reader tells apart.
  - A server started by these tests can ask no other computer: its connections go to a proxy that does not exist. So a
    ticked box always ends in the failed download here. The download itself is tested in Java (`ClipFetcherTest`,
    `ClipDownloadTest`, `CourseVideosTest`), against a server on the same computer.
  - Each run saves pictures of Today and Lessons, 1280, 640 and 320 pixels wide, to `test-results/course-videos/`.
- `tests/office-look.spec.ts`
  - On Today, on Lessons, on lesson 01 with its help open and on Results with a run in every state: the back of the page
    and of a card and the font are the office look's, every text that shows has a contrast of at least 4.5 to 1 with
    what lies behind it, and nothing scrolls sideways in a window 1280, 640 or 320 pixels wide.
  - The line around the claim and the main button have the office look's colors. While the button is off it looks off,
    and its text can still be read.
  - Each run saves a picture of each page, 1280 and 640 pixels wide, to `test-results/office-look/` and to the HTML
    report. They are for a person to look at and are never compared.
- `tests/results-page.spec.ts`
  - The start address opens Today. The Results entry of its menu opens Results, which says that nothing has run yet.
  - A finished run lands in the home's event log while Results is open. With no reload, the page shows the run under its
    lesson's title, each planted bug with its verdict in words, the hint of the bug that escaped, and a hidden bug marked
    as hidden.
  - `TEST-CONDITION-CONTRACT-17`, two tests: Results stops saying that it is live and says that it may be out of date,
    once when the server stops and once when only the live stream is down and the server still answers.
- `tests/server-start-and-stop.spec.ts`
  - `TEST-CONDITION-FRONTEND-13`: on Today, the header shows the running text and hides the stopped text while the
    server answers, and the development profile banner names the test's own home, so the server never ran on yours.
  - The second test stops the server while Today is open: the header shows the stopped text and hides the running
    text, with no reload. It is the first half of the start-from-IDE journey `JOURNEY-04` and of the server state
    condition `TEST-CONDITION-FRONTEND-12`. When the other half is built (the server starts again and the page comes
    back), the test takes those two IDs and moves to the file names the pending ledger lists for them,
    `j04-start-from-ide.spec.ts` and `server-state.spec.ts`.
- `tests/today-live-update.spec.ts`
  - `TEST-CONDITION-CONTRACT-06`: Today shows lesson 01's exercise as the next item; a finished run that catches every
    visible planted bug lands in the home's event log; with no reload, the next item becomes lesson 02's exercise. The
    run is written straight to the event log here; the full chain, with a real learner test run, belongs to the first
    green journey `JOURNEY-01`.
- `tests/waiting-clicks.spec.ts`, in the full Chromium, since the headless shell never keeps a left page for the Back
  button
  - After seven pages in one tab, the next click does not wait: a left page holds no live connection.
  - With six Kalinka tabs in the background, a seventh opens.
  - A tab in the background shows the runs that landed meanwhile once it comes to the front.
  - A page never holds two live connections, also when the server refused its first one.

## In the pipeline

The `e2e` job of the CI workflow runs these tests on each push to main, on Linux, Windows and macOS: it builds the
server's jar, installs from the lockfile with install scripts off, downloads both Chromium builds and runs
`npm test`. The HTML report is kept when the job fails. Dependabot proposes npm updates for this folder once a week.

## Names and IDs

A test whose behavior a test design document names starts its title with that ID, for example
`TEST-CONDITION-CONTRACT-06`. Planned tests are listed in the pending ledger
(`academy-testkit/src/test/resources/pending-test-ids.txt`): the build fails as soon as a file named there exists,
or a title starts with an ID listed there, until the line is removed. So a test here takes a listed ID or file name
only when it covers all of it.

No test is skipped, retried or made to wait a fixed time.
