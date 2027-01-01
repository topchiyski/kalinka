# Test design: frontend

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Test design index](README.md)

*Version 1.0.0 · last reviewed 2026-12-30 · test basis: the product scope of the version 1 screens, the [technical design](../../design/technical-design.md) and its [screen contract](../../design/technical-design.md#67-the-screen-contract) · risks: [RISK-01](../risk-register.md#register), [RISK-07](../risk-register.md#register), [RISK-11](../risk-register.md#register), [RISK-12](../risk-register.md#register), [RISK-18](../risk-register.md#register), [RISK-19](../risk-register.md#register), [RISK-21](../risk-register.md#register)*

The version 1 screens are server-built pages: Thymeleaf templates with htmx, served by `academy-server`. The page logic and every word are rendered in Java and tested there, with Spring MVC page tests and AssertJ ([TEST-DECISION-12](../decisions.md#test-decision-12-page-logic-and-words-are-tested-in-java)). The classes that render verdict and claim text join the mutation targets when they are built. The browser layer is tested by Playwright Test with TypeScript and kept thin ([TEST-DECISION-10](../decisions.md#test-decision-10-browser-tests-use-playwright-test-with-typescript)).

The screens: Today, Lessons, a lesson page, Results, Guides, Skill card, Help, About, settings in the header, and the Shelf page. Their job is to show the server's facts truthfully. Tests focus on every state a page can show, honest wording and accessibility.

## Page test conditions

Page tests live in `academy-server`, one class per screen. `TemplatesTest` checks the header every page shares, and `PageAssetsTest` and `PageGuardTest` check the files a page loads: htmx from its webjar, the page script and stylesheet from the server, no other host, and the localhost guard over each. A condition whose subject is the browser itself, such as motion, is tested in `browser-tests/`, the planned folder for Playwright Test.

| ID | Screen and condition | Expected | Technique | Automated in |
|---|---|---|---|---|
| TEST-CONDITION-FRONTEND-01 | Results, with one planted bug each `CAUGHT`, `ESCAPED`, `ERRORED` | Three distinct states, each with text and icon (never color alone); escaped shows its hint; errored says "crashed, not counted" | Equivalence partitioning | `ResultsPageTest` |
| TEST-CONDITION-FRONTEND-02 | Today, first start after setup | Setup shown as completed step 1 (honest endowed progress) | State transition | `TodayPageTest` |
| TEST-CONDITION-FRONTEND-03 | Every page, when the server reports a non-default academy home | Persistent "DEV PROFILE (development profile): path" banner on every page | Decision table | `TemplatesTest` |
| TEST-CONDITION-FRONTEND-04 | Lessons, with exercises not started, in progress and complete | Correct state per exercise, in words; an exercise of the final project marked; counts match the progress answer exactly, never a percentage; the list loads again when progress changes | Equivalence partitioning | `LessonsPageTest` |
| TEST-CONDITION-FRONTEND-05 | Today and Results, live stream disconnected | "Reconnecting" indicator; the last result is marked stale, never shown as live | State transition | `TodayPageTest`, `ResultsPageTest` |
| TEST-CONDITION-FRONTEND-06 | Guides, with lesson markdown, a Mermaid block, an external link and an embedded `<script>` | Markdown and diagram render; external link has `rel="noopener noreferrer"`; script is not executed (see [SECURITY-08](../non-functional/security.md#test-conditions)) | Error guessing | `GuidesPageTest` |
| TEST-CONDITION-FRONTEND-07 | Settings, reset | Requires explicit confirmation; afterwards offers "restore previous progress" | State transition | `SettingsPageTest` |
| ~~TEST-CONDITION-FRONTEND-08~~ | ~~Every API fixture renders~~ | Retired: server-built pages read no API fixture in the browser, so there is nothing to render | | |
| TEST-CONDITION-FRONTEND-09 | Every page, all words | None match the banned-pattern list (streak loss, guilt, fake urgency, fake social proof) | Checklist-based | `PageWordsTest` |
| TEST-CONDITION-FRONTEND-10 | Every page, `prefers-reduced-motion: reduce` | Celebration and transition animations disabled | Equivalence partitioning | `motion.spec.ts` |
| TEST-CONDITION-FRONTEND-11 | Results, an errored run and a not-graded run | Each has its own state, with text and icon; neither is shown as caught | Equivalence partitioning | `ResultsPageTest` |
| TEST-CONDITION-FRONTEND-12 | Today and Results, the server stops | The banner reads "Kalinka has stopped. Press Start Kalinka in your IDE."; no result is shown as live while it shows | State transition | `server-state.spec.ts` |
| TEST-CONDITION-FRONTEND-13 | The header, while the server answers | The header line reads "Kalinka is running" | State transition | `TemplatesTest` |
| TEST-CONDITION-FRONTEND-14 | Skill card and Results, a claim with a best run and a latest run | The best run counts for the claim; when the latest run catches fewer, the drop shows beside the claim. Boundaries: latest equal to best, one fewer, zero, one more | Boundary values | `SkillCardPageTest`, `ResultsPageTest` |
| TEST-CONDITION-FRONTEND-15 | Skill card at the end of course 1 | The one "course complete" state, eight claims each with its evidence; nothing that counts or rewards volume | Use-case | `SkillCardPageTest` |
| TEST-CONDITION-FRONTEND-16 | A lesson page with a prediction | Points to the prediction in the learner's test file, above the TODO, as file name:line; says where to write each exercise's test, as file name:line; its only buttons open an exercise's file in the IDE, one for each exercise with a place, each sending only to its own lesson's address; no form and no input but the offer of the course videos, which stands there while one is missing; nothing stored or scored; answers GET only | Checklist-based | `LessonPageTest` |
| TEST-CONDITION-FRONTEND-17 | A lesson page and Results, the outcome of Open in IDE | Opened: nothing extra, and the first success is remembered. Starting: one line naming the IDE. Failed: the copy line with file name:line and the Go to File shortcut of the chosen IDE. Always: the "Didn't open?" link. See the [decision table](#decision-table-what-the-page-shows-after-open-in-ide) | Decision table | the Open in IDE tests for the server's answer; the Open in IDE page tests for a lesson page, as the [screen contract](screen-contract.md#screen-facts) names them; Results and the first success remembered in planned tests |
| TEST-CONDITION-FRONTEND-18 | A lesson page and Today, the run shortcut | The run shortcut of the chosen IDE; none when no IDE is chosen | Decision table | `LessonPageTest` |
| TEST-CONDITION-FRONTEND-19 | The setup check | The system name is read from the setup check, never typed into a page; the setup check has a row for blocked videos, with its fix | Equivalence partitioning | `SetupReportTest` |
| TEST-CONDITION-FRONTEND-20 | A lesson page, a clip | Nothing loads or plays before the learner asks; a press plays the clip with its captions on; closing it, or opening another one, stops it; its words are one press away, and show by themselves when the browser cannot play it; captions and audio description as [ACCESSIBILITY-10](../non-functional/accessibility.md#test-conditions) says | State transition | `LessonClipsTest`; the player itself in the browser tests (`lesson-clips.spec.ts`) |
| TEST-CONDITION-FRONTEND-21 | About, the giving links | Rendered from the repository's funding file, one per line, each https and on the allow list | Equivalence partitioning | `AboutPageTest` |
| TEST-CONDITION-FRONTEND-22 | The Shelf page | Every endpoint of the Shelf API specification is shown; its examples come from the seed data | Checklist-based | `ShelfPageTest` |
| TEST-CONDITION-FRONTEND-23 | Every page, words about time and checks | No time promise (the page says "your catches show here after the run"); "cannot drift" only beside its named build check; no weekly rhythm | Checklist-based | `PageWordsTest` |
| TEST-CONDITION-FRONTEND-24 | Help, Ask a person | Questions are answered in English; Bulgarian questions are welcome | Checklist-based | `HelpPageTest` |
| TEST-CONDITION-FRONTEND-25 | Every shipped template | No prototype-only control | Checklist-based | `TemplatesTest` |
| TEST-CONDITION-FRONTEND-26 | Every page, commands and product words | Each comes from the product (the start command is read from Kalinka: `academy.cmd` or `./academy`); none is typed into a template | Checklist-based | `TemplatesTest` |
| TEST-CONDITION-FRONTEND-27 | Every page, the menu | The same menu on every page, in this order: Today, Lessons, Results, Guides, Skill card, Help, About, with settings in the header; the page the learner is on is marked | Checklist-based | `TemplatesTest` |
| TEST-CONDITION-FRONTEND-28 | Every page, the look | One stylesheet and one layout on every page, light only in version 1; no look selector in any page or setting | Checklist-based | `TemplatesTest` |
| TEST-CONDITION-FRONTEND-29 | Settings and Results, sound | Sound is off by default; the one optional catch sound plays only on a real catch, only when the learner turned it on, and never otherwise | Decision table | `SettingsPageTest`, `ResultsPageTest` |
| TEST-CONDITION-FRONTEND-30 | Results, the spot fill | The one short spot fill plays once on a real catch only, never on a pass or a load, and not at all under reduced motion | Decision table | `catch-effects.spec.ts` |
| TEST-CONDITION-FRONTEND-31 | About, values and promises | Shows what Kalinka values (three) and what it promises (four), read from the product; the download promise word for word: "Kalinka downloads only its own course files, checks every one, and never sends anything about you." | Checklist-based | `AboutPageTest` |
| TEST-CONDITION-FRONTEND-32 | Every template, the word list | No word that the [word list](../../../contracts/word-list.md) replaces appears in a template | Checklist-based | `PageWordsTest` |
| TEST-CONDITION-FRONTEND-33 | Lessons and lesson pages, the videos | Every course 1 lesson has at least one clip in the course's clip list; its page shows the clip once its video is here ([TEST-CONDITION-CONTRACT-11](screen-contract.md#screen-facts)) | Checklist-based | `ClipListTest` |

The Go to File shortcuts, written with the keys' full names: IntelliJ IDEA Control+Shift+N, on a Mac Command+Shift+O; Visual Studio Code Control+P, on a Mac Command+P.

## State transitions

The server, as the pages see it:

| State | Event | Next state | Checked by |
|---|---|---|---|
| Starting | The server answers | Running: the header reads "Kalinka is running" | TEST-CONDITION-FRONTEND-13 |
| Running | The server stops | Stopped: the stopped banner on Today and Results; no result shown as live | TEST-CONDITION-FRONTEND-12 |
| Running | The live stream drops while the server answers | Reconnecting: the last result is marked stale | TEST-CONDITION-FRONTEND-05 |
| Stopped | The learner presses Start Kalinka in the IDE | Running again: the banner goes, live results come back | TEST-CONDITION-FRONTEND-12, TEST-CONDITION-FRONTEND-13 |

An Open in IDE request:

| State | Event | Next state | Checked by |
|---|---|---|---|
| Asked | The page names the exercise to the local server, which finds its file and line | Starting | TEST-CONDITION-FRONTEND-17 |
| Starting | The server reports that the IDE opened the file | Opened: nothing extra shows; the first success is remembered | TEST-CONDITION-FRONTEND-17 |
| Starting | The server's wait ends while the IDE still starts | Still starting: one line naming the IDE | TEST-CONDITION-FRONTEND-17 |
| Starting | The server reports a failure, or no IDE is found | Failed: the copy line with the Go to File shortcut | TEST-CONDITION-FRONTEND-17, TEST-CONDITION-FRONTEND-18 |

## Decision table: what the page shows after Open in IDE

The "Didn't open?" link shows in every cell.

| The server's answer | IntelliJ IDEA chosen | Visual Studio Code chosen | No IDE chosen |
|---|---|---|---|
| Opened | Nothing extra; the first success is remembered | Nothing extra; the first success is remembered | Nothing extra; the first success is remembered |
| Still starting | "Starting IntelliJ IDEA. This can take a few minutes." | "Starting Visual Studio Code. This can take a few minutes." | "Starting your IDE. This can take a few minutes." |
| Failed, with a reason | The copy line, file name:line, with Control+Shift+N (on a Mac Command+Shift+O) | The copy line, file name:line, with Control+P (on a Mac Command+P) | The copy line, file name:line, with no shortcut |
| No IDE found | The copy line with Control+Shift+N (on a Mac Command+Shift+O) | The copy line with Control+P (on a Mac Command+P) | The copy line, with no shortcut |

The system (Windows, Mac or Linux) decides which shortcut shows. The server runs on the learner's own computer, so it reads the system from its own `os.name` property until the setup check is built, and from the setup check then (TEST-CONDITION-FRONTEND-19). Conditions: TEST-CONDITION-FRONTEND-17 and TEST-CONDITION-FRONTEND-18.

## Equivalence partitions and boundary values

| Input | Valid classes and boundaries | Invalid classes | Condition |
|---|---|---|---|
| The line an Open in IDE button opens | 1; the last line of the file | 0; past the end of the file: no page sends a line, the server finds it in the file | TEST-CONDITION-FRONTEND-17 |
| The latest run against the best run of a claim | Equal; one fewer; zero; one more | | TEST-CONDITION-FRONTEND-14 |
| A run's outcome on Results | Caught, escaped, errored, not graded | | TEST-CONDITION-FRONTEND-01, TEST-CONDITION-FRONTEND-11 |

The path rules of Open in IDE are the server's, and live in the [security spec](../non-functional/security.md#test-conditions) (SECURITY-11).

## Error guessing

What the screens most likely get wrong, each checked by the condition beside it:

- A verdict shown by color only (TEST-CONDITION-FRONTEND-01).
- A stale result shown as live (TEST-CONDITION-FRONTEND-05, TEST-CONDITION-FRONTEND-12).
- The drop hidden when the best run is from an older day (TEST-CONDITION-FRONTEND-14).
- The copy line missing when Open in IDE times out (TEST-CONDITION-FRONTEND-17).
- A command or a system name typed into a template (TEST-CONDITION-FRONTEND-19, TEST-CONDITION-FRONTEND-26).

## End-to-end journeys

Playwright Test drives the browser; the lesson test is run by the JUnit Platform Launcher from the same job, so the full chain (test JVM → event log → server → SSE → browser) is real. Run on Ubuntu, macOS and Windows. The journey files live in `browser-tests/`, the planned folder.

| ID | Journey | Assertions | Automated in |
|---|---|---|---|
| JOURNEY-01 | First green: start Kalinka, open the lesson page, run the reference solution of exercise `rest-assured/01-first-request/exercise-1` | Results shows all planted bugs caught; IDE-side result tree (from the launcher's report) and results page agree on every planted bug (differential check); latency sample recorded for [PERFORMANCE-01](../non-functional/performance.md#test-conditions) | `j01-first-green.spec.ts` |
| JOURNEY-02 | Escaped bug: run the lesson's bad example | Results shows at least one escaped planted bug with its hint; launcher report shows the same planted bug failed | `j02-escaped-bug.spec.ts` |
| JOURNEY-03 | Persistence: complete an exercise, restart the server, reload; then reset and restore | Progress survives restart; reset shows zero; restore brings it back exactly | `j03-restart-persistence.spec.ts` |
| JOURNEY-04 | Start from the IDE: run the command the "Start Kalinka" run setting runs, then stop the server | The browser opens on Today; the header reads "Kalinka is running"; after the stop, the stopped banner shows | `j04-start-from-ide.spec.ts` |
| JOURNEY-05 | Open in IDE with a fake IDE: follow a result's link, then force a failure | The fake IDE is asked to open the file at its line; the forced failure shows the copy line | `j05-open-in-ide.spec.ts` |

Five journeys, deliberately. Every other page behavior is covered by page tests, where it is fast and precise ([TEST-DECISION-05](../decisions.md#test-decision-05-thin-end-to-end-layer)).

## Visual regression

| Scope | Covers | Runner |
|---|---|---|
| The version 1 screens, with every verdict and run state | Light theme; 1280 px and 390 px widths | Playwright Test screenshot assertions, Ubuntu only |

Baselines change only in a pull request that explains why. A visual diff is never "fixed" by updating the baseline without that explanation.

## Exploratory

[CHARTER-10](../exploratory/charters.md#charter-10-the-version-1-screens-walk) walks each screen in its own session, with its state transitions and the banned-mechanics list.

## Accessibility

Covered in the [accessibility spec](../non-functional/accessibility.md): planned axe scans of every screen and state reached by JOURNEY-01 to JOURNEY-05, plus manual keyboard and screen-reader checks.
