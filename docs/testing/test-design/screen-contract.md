# Test design: the screen contract and the server jobs

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Test design index](README.md)

*Version 1.0.0 · last reviewed 2026-12-30 · test basis: the [screen contract](../../design/technical-design.md#67-the-screen-contract) and the [jobs the server does for the pages](../../design/technical-design.md#68-jobs-the-server-does-for-the-pages) in the technical design · risks: [RISK-01](../risk-register.md#register), [RISK-04](../risk-register.md#register), [RISK-07](../risk-register.md#register), [RISK-11](../risk-register.md#register), [RISK-12](../risk-register.md#register), [RISK-17](../risk-register.md#register), [RISK-18](../risk-register.md#register), [RISK-19](../risk-register.md#register), [RISK-20](../risk-register.md#register), [RISK-21](../risk-register.md#register)*

The version 1 screens show only what the server reports. Each screen has a screen model, built in Java, and a page shows only the fields of its model. These conditions check the models and the jobs the server does for the pages, not the pages in a browser: the page conditions of the [frontend spec](frontend.md) rest on them.

Core tests assert with AssertJ only; JUnit is only the runner. The screen model tests are built with the page foundation, one class per screen model, each name ending in `ModelTest`. The first part of the page foundation checks the header in `TemplatesTest` and Today's next item in `TodayPageTest`, each with the page it renders. The second part checks the Lessons page in `LessonsModelTest` and a lesson page in `LessonPageModelTest`; the exercise locator, which finds where the learner writes each exercise's test, is checked in `ExerciseLocatorTest`. The Results page is checked in `ResultsModelTest` and `ResultsPageTest`, and its live and stale texts in the browser too, in `results-page.spec.ts`. The built part of TEST-CONDITION-CONTRACT-13, each planted bug with its verdict and its hint, is checked in `ResultsModelTest`; the condition stays pending until the progress answer carries the caught message. The lesson page's half of TEST-CONDITION-CONTRACT-12 is automated: the copy line (file name:line) beside each exercise in `LessonPageModelTest`, the outcomes with their reasons, copy line and Go to File keys in `OpenOutcomeModelTest`, and the button, its "Didn't open?" help and the rendered outcome in `OpenInIdePageTest`; the condition stays pending until Results shows the same outcome. The job tests are built with the server jobs, before the page foundation. Until a test exists, its ID is in the [pending test list](../../../academy-testkit/src/test/resources/pending-test-ids.txt).

## Screen facts

| ID | Screen and fact | Expected | Technique | Automated in |
|---|---|---|---|---|
| TEST-CONDITION-CONTRACT-01 | Every page, the menu | The header model holds the menu in the fixed order Today, Lessons, Results, Guides, Skill card, Help, About, and marks the page the learner is on; only a page that is built has an entry; the words of each entry come from the product's message source. Settings in the header are checked with the settings page (TEST-CONDITION-CONTRACT-23) | Checklist-based | `TemplatesTest` |
| TEST-CONDITION-CONTRACT-02 | Every page, the server state | The header model holds one of three states: running (the server answers), reconnecting (the server answers and the live stream dropped) or stopped (the server does not answer); a page the server renders starts running, and the page script changes the state from the stream connection and the server's answer, never a template | State transition | `TemplatesTest` |
| TEST-CONDITION-CONTRACT-03 | Every page, the two server texts | Both texts are in the page from the moment it is rendered, word for word: "Kalinka is running" and "Kalinka has stopped. Press Start Kalinka in your IDE."; the page only shows or hides them, since a stopped server sends no words. Reconnecting shows the running text, since the server still answers | State transition | `TemplatesTest` |
| TEST-CONDITION-CONTRACT-04 | Every page, the dev profile banner | Present exactly when the progress answer says the academy home is a development profile; absent otherwise | Decision table | `TemplatesTest` |
| TEST-CONDITION-CONTRACT-05 | Today, the setup step | Step 1 is complete when every row of the setup check worked; otherwise the model holds the first failed row's fix field | Decision table | `TodayModelTest` |
| TEST-CONDITION-CONTRACT-06 | Today, the next item | The first exercise, in lesson and item order, that is not complete, named by its number, its lesson's title a link to the lesson page; none when every exercise is complete. An item of another type is never the next item, since no test run completes it. The page loads the next item again when the live stream says progress changed. Boundaries: no exercise complete, one exercise left, every exercise complete | Boundary values | `TodayPageTest`, `LiveUpdateIT` |
| TEST-CONDITION-CONTRACT-07 | Today and a lesson page, the run shortcut and the start command | The run shortcut of the saved IDE choice, or none when no IDE is chosen; the start command for the system the setup check reports | Decision table | `TodayModelTest`, `LessonPageModelTest` |
| TEST-CONDITION-CONTRACT-08 | Lessons, the state of each item | Not started (no attempt), in progress (attempts, not complete) or complete, worked out in Java from the item's attempts and its complete flag | Equivalence partitioning | `LessonsModelTest` |
| TEST-CONDITION-CONTRACT-09 | Lessons, the counts | The course's items complete and items total, exactly as the progress answer holds them; never a percentage. Boundaries: none complete, all complete | Boundary values | `LessonsModelTest` |
| TEST-CONDITION-CONTRACT-10 | A lesson page, title, claim and prediction | Title and claim word for word from the lesson's front-matter; the prediction pointer is the learner's test file and the line of the prediction comment above the TODO, as file name:line; absent when the lesson has no prediction item or its test file no prediction comment; no field stores or scores a prediction | Checklist-based | `LessonPageModelTest` |
| TEST-CONDITION-CONTRACT-11 | A lesson page, the clips | A step has its button, with the clip's length, exactly while the clip list names a clip for it and its video is in the clip folder with the listed size and checksum; a listed clip whose video is missing, a step with no clip and a lesson with no clip show nothing | Equivalence partitioning | `LessonClipsTest` |
| TEST-CONDITION-CONTRACT-12 | A lesson page and Results, the outcome of Open in IDE | From the server's answer (result, reason, IDE, file name, line): opened adds nothing; starting adds one line naming the IDE; failed or no IDE found gives the copy line, file name:line, with the Go to File keys of the chosen IDE for the system, or no keys when no IDE is chosen; the "Didn't open?" link in every case | Decision table | `LessonPageModelTest`, `OpenOutcomeModelTest`, `OpenInIdePageTest`, `ResultsModelTest` |
| TEST-CONDITION-CONTRACT-13 | Results, each planted bug | Caught, escaped or errored, from the bug's verdict; only caught counts; the hint only on a visible escaped bug; the caught message only on a visible caught bug | Equivalence partitioning | `ResultsModelTest` |
| TEST-CONDITION-CONTRACT-14 | Results, the run state | Graded; not graded (the run on the bug-free Shelf failed: status `FAILED` and no bug outcomes); or errored (status `ABORTED`). A run that was not graded or errored counts no bug as caught | Equivalence partitioning | `ResultsModelTest` |
| TEST-CONDITION-CONTRACT-15 | Results, a hidden bug | Shown by its ID only: no hint and no message | Checklist-based | `ResultsModelTest` |
| TEST-CONDITION-CONTRACT-16 | Results, the drop | Present when the latest graded run of an exercise caught fewer planted bugs than its best run, with both counts; a latest run that was not graded or errored shows its own run state, not a drop. Boundaries: latest equal to best (no drop), one fewer (drop), zero (drop), one more (a new best, no drop) | Boundary values | `ResultsModelTest` |
| TEST-CONDITION-CONTRACT-17 | Results, live or stale | The last result is live only while the server state is running; it is marked stale while reconnecting or stopped | State transition | `ResultsPageTest`, `results-page.spec.ts` |
| TEST-CONDITION-CONTRACT-18 | Guides | The body is the lesson markdown, sanitized in Java; the model adds no sentence of its own | Checklist-based | `GuidesModelTest` |
| TEST-CONDITION-CONTRACT-19 | Skill card, each claim | Claim, caught count, total and earned from the skill card answer, which counts each exercise's best attempt; the drop of [TEST-CONDITION-CONTRACT-16](#screen-facts) beside the claim, never taking the claim away | Boundary values | `SkillCardModelTest` |
| TEST-CONDITION-CONTRACT-20 | Skill card, course complete | Course complete exactly when the lessons earned equal the course's lesson count (eight for course 1), each claim with its evidence; the final project on its own line; no field counts runs, attempts or days. Boundaries: one lesson short (not complete), every lesson earned (complete) | Boundary values | `SkillCardModelTest` |
| TEST-CONDITION-CONTRACT-21 | Help | The Ask a person words from the product's message source; the feedback address read from the product's file; the diagnose command for the system the setup check reports | Checklist-based | `HelpModelTest` |
| TEST-CONDITION-CONTRACT-22 | About | The three values and the four promises from one product source; the download promise word for word: "Kalinka downloads only its own course files, checks every one, and never sends anything about you."; the giving section from the giving links job, absent when the job reports no valid line | Checklist-based | `AboutModelTest` |
| TEST-CONDITION-CONTRACT-23 | Settings, in the header | Reset asks for confirmation; the undo is offered only while the server still accepts it; sound is off until the learner turns it on; the IDE shown is the saved choice | State transition | `SettingsModelTest` |
| TEST-CONDITION-CONTRACT-24 | The Shelf page | One entry for each endpoint row of the Shelf API specification, in its order; each example from the Shelf's seed data | Checklist-based | `ShelfPageModelTest` |
| TEST-CONDITION-CONTRACT-25 | Every screen model, the numbers | Every number is a count read from the read model; no percentage and no number typed into a model or a template | Checklist-based | `EveryScreenModelTest` |
| TEST-CONDITION-CONTRACT-26 | Every screen model, states and controls | Every state and every control a page shows is a value of its model; no prototype-only control | Checklist-based | `EveryScreenModelTest` |
| TEST-CONDITION-CONTRACT-27 | Every screen model, the words | Every text field names its source: the word list, a message source of the product, lesson front-matter or a file the product reads; a field with no source is not shown; no word the word list replaces; no time promise | Checklist-based | `EveryScreenModelTest` |
| TEST-CONDITION-CONTRACT-28 | Every screen model, the weekly rhythm | No model reads the weekly plan of the progress answer; no page shows a weekly rhythm | Checklist-based | `EveryScreenModelTest` |

## Server jobs

The page asks, the local server does the job and reports. The security rules of the jobs are [SECURITY-14 to SECURITY-21](../non-functional/security.md#test-conditions).

| ID | Job and condition | Expected | Technique | Automated in |
|---|---|---|---|---|
| TEST-CONDITION-JOBS-01 | The setup check, its rows | One row each: system name, Java version, IDE found, port 8080, start command, lesson videos, diagnose command; each row worked or failed, and a failed row has its fix field | Checklist-based | `SetupReportTest` |
| TEST-CONDITION-JOBS-02 | The setup check, on each system | Windows, Mac and Linux: the system name read, never typed; the start command `academy.cmd` on Windows and `./academy` elsewhere; the diagnose command for the same system | Equivalence partitioning | `SetupReportTest` |
| TEST-CONDITION-JOBS-03 | The setup check, the lesson videos row | Worked when every video is ready; downloading while the download runs; failed with its fix when a video is blocked (a host refused, no network, a checksum that does not match) | Equivalence partitioning | `SetupReportTest` |
| TEST-CONDITION-JOBS-04 | The video download, when it runs | It starts only when the learner says yes, on Today or at the offer on Lessons and the lesson pages, and runs in the background while the pages answer; an empty box fetches nothing; the answer is remembered; a second press starts no second download; once every video is here, no request is made again | State transition | `ClipDownloadTest`, `CourseVideosTest` |
| TEST-CONDITION-JOBS-05 | The video download, writing a file | Each file is written under a temporary name and renamed to its name from the checksum list only after its checksum matches; a stopped or failed download leaves nothing under that name, and an unfinished file is removed at the next start; with too little free space for the missing videos none is asked for | State transition | `ClipFetcherTest`, `CourseVideosTest` |
| TEST-CONDITION-JOBS-06 | The video download, hosts and redirects | https only; the first request goes to github.com, under this repository's release download path; no redirect, or one redirect to a host under `githubusercontent.com`, is followed; a second redirect, a redirect to any other host or a plain http address is refused, and the video is not kept | Boundary values | `ClipFetcherTest` |
| TEST-CONDITION-JOBS-07 | The video download, the clip list | One entry per video: the lesson's item, version, length, size, SHA-256 and the tag of its release, which starts with `clips-`; an entry that breaks a rule is left out with one warning, and the others stay | Equivalence partitioning | `ClipListTest` |
| TEST-CONDITION-JOBS-08 | The video download, what a page shows | Unasked: the question on Today, the offer on Lessons and a lesson page. Waiting: the offer. Running: how many videos are here. Failed: a plain line and another try, which fetches only what is missing. Complete: nothing. A video counts as here only after its checksum matched | State transition | `ClipDownloadTest`, `VideosModelBuilderTest`, `CourseVideosTest` |
| TEST-CONDITION-JOBS-09 | The giving links, a platform key | A platform key with an account name gives one link, built from that key's fixed pattern held in Kalinka; the link is https and its host is on the allow list | Equivalence partitioning | `GivingLinksTest` |
| TEST-CONDITION-JOBS-10 | The giving links, a custom https link on an allowed host | Shown as written, on its own line | Equivalence partitioning | `GivingLinksTest` |
| TEST-CONDITION-JOBS-11 | The giving links, a custom link whose host is not on the allow list, or that is not https | Skipped and never shown; named in the setup check | Equivalence partitioning | `GivingLinksTest` |
| TEST-CONDITION-JOBS-12 | The giving links, an unknown key | Skipped and never shown; named in the setup check | Equivalence partitioning | `GivingLinksTest` |
| TEST-CONDITION-JOBS-13 | The giving links, no funding file or no valid line | The job reports no link; About has no giving section, and nothing is invented | Boundary values | `GivingLinksTest` |
| TEST-CONDITION-JOBS-14 | Open in IDE, the saved IDE choice | Choosing an IDE from the server's own table writes one `ide.chosen` event through the event log writer; a choice that names anything else, a program or a path is refused and writes nothing; the finder asks, in order, the IDE running now, the saved choice, the installed IDEs, then gives the plain message; nothing about the choice is kept in the browser | Decision table | `SavedIdeChoiceTest` |
| TEST-CONDITION-JOBS-15 | Open in IDE, the first success | The first "opened" answer writes one `ide.opened` event; a later success writes none; nothing about it is kept in the browser | State transition | `SavedIdeChoiceTest` |
| TEST-CONDITION-JOBS-16 | The first start | On a start with a profile that holds no progress, the server starts quietly, the browser opens on Today and the server asks the Open in IDE job to open lesson 01; a failure there shows on Today with the copy line and stops nothing | Use-case | `FirstStartTest` |
| TEST-CONDITION-JOBS-17 | The "Start Kalinka" run setting | One for IntelliJ IDEA and one for Visual Studio Code, in the repository; each runs the same start as the terminal command | Checklist-based | `FirstStartTest` |
| TEST-CONDITION-JOBS-18 | Every job, a failure | Each job reports worked or failed, and a failure carries its fix field; no job fails without a report | Error guessing | `SetupReportTest`, `ClipDownloadTest`, `GivingLinksTest`, `SavedIdeChoiceTest`, `FirstStartTest` |

## Boundary values

| Input | Valid classes and boundaries | Invalid classes | Condition |
|---|---|---|---|
| Exercises complete, for Today's next item | None; all but one; all; no lesson at all | | TEST-CONDITION-CONTRACT-06 |
| The latest graded run against the best run of an exercise | Equal; one fewer; zero; one more | | TEST-CONDITION-CONTRACT-16 |
| The lessons earned against the course's lesson count | One short; equal | | TEST-CONDITION-CONTRACT-20 |
| Redirects on a video download | None; one, to a host under `githubusercontent.com` | Two; one to another host; plain http | TEST-CONDITION-JOBS-06 |
| Lines of the funding file | None; one valid line; several | A link not https; a host not allowed; an unknown key | TEST-CONDITION-JOBS-09 to TEST-CONDITION-JOBS-13 |

## What the page conditions rest on

Every page condition of the [frontend spec](frontend.md#page-test-conditions) and every product requirement of the version 1 screens in the [matrix](../traceability-matrix.md#forward-traceability-requirement-to-tests), with the screen fact or server job it rests on. Four rest on the stylesheet or the browser alone, with no server fact; that is named, not a gap.

| Condition or requirement | Rests on |
|---|---|
| [TEST-CONDITION-FRONTEND-01](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-13 |
| [TEST-CONDITION-FRONTEND-02](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-05 |
| [TEST-CONDITION-FRONTEND-03](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-04 |
| [TEST-CONDITION-FRONTEND-04](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-08, TEST-CONDITION-CONTRACT-09 |
| [TEST-CONDITION-FRONTEND-05](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-02, TEST-CONDITION-CONTRACT-17 |
| [TEST-CONDITION-FRONTEND-06](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-18 |
| [TEST-CONDITION-FRONTEND-07](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-23 |
| [TEST-CONDITION-FRONTEND-08](frontend.md#page-test-conditions) | Retired; rests on nothing |
| [TEST-CONDITION-FRONTEND-09](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-27 |
| [TEST-CONDITION-FRONTEND-10](frontend.md#page-test-conditions) | The stylesheet and the browser's reduced motion setting; no server fact |
| [TEST-CONDITION-FRONTEND-11](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-14 |
| [TEST-CONDITION-FRONTEND-12](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-02, TEST-CONDITION-CONTRACT-03 |
| [TEST-CONDITION-FRONTEND-13](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-02, TEST-CONDITION-CONTRACT-03 |
| [TEST-CONDITION-FRONTEND-14](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-16, TEST-CONDITION-CONTRACT-19 |
| [TEST-CONDITION-FRONTEND-15](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-20 |
| [TEST-CONDITION-FRONTEND-16](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-10 |
| [TEST-CONDITION-FRONTEND-17](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-12, TEST-CONDITION-JOBS-15 |
| [TEST-CONDITION-FRONTEND-18](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-07, TEST-CONDITION-JOBS-14 |
| [TEST-CONDITION-FRONTEND-19](frontend.md#page-test-conditions) | TEST-CONDITION-JOBS-01, TEST-CONDITION-JOBS-02, TEST-CONDITION-JOBS-03 |
| [TEST-CONDITION-FRONTEND-20](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-11, TEST-CONDITION-JOBS-08 |
| [TEST-CONDITION-FRONTEND-21](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-22, TEST-CONDITION-JOBS-09 to TEST-CONDITION-JOBS-13 |
| [TEST-CONDITION-FRONTEND-22](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-24 |
| [TEST-CONDITION-FRONTEND-23](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-27, TEST-CONDITION-CONTRACT-28 |
| [TEST-CONDITION-FRONTEND-24](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-21 |
| [TEST-CONDITION-FRONTEND-25](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-26 |
| [TEST-CONDITION-FRONTEND-26](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-27, TEST-CONDITION-JOBS-02 |
| [TEST-CONDITION-FRONTEND-27](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-01 |
| [TEST-CONDITION-FRONTEND-28](frontend.md#page-test-conditions) | The stylesheet and the layout; no server fact |
| [TEST-CONDITION-FRONTEND-29](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-23, TEST-CONDITION-CONTRACT-13 |
| [TEST-CONDITION-FRONTEND-30](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-13 (a real catch); the motion itself is the browser's |
| [TEST-CONDITION-FRONTEND-31](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-22 |
| [TEST-CONDITION-FRONTEND-32](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-27 |
| [TEST-CONDITION-FRONTEND-33](frontend.md#page-test-conditions) | TEST-CONDITION-CONTRACT-11, TEST-CONDITION-JOBS-07 |
| [PRODUCT-7](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-10 |
| [PRODUCT-8](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-11, TEST-CONDITION-JOBS-03 to TEST-CONDITION-JOBS-08 |
| [PRODUCT-9](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-22, TEST-CONDITION-JOBS-09 to TEST-CONDITION-JOBS-13 |
| [PRODUCT-10](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-12, TEST-CONDITION-JOBS-14, TEST-CONDITION-JOBS-15 |
| [PRODUCT-11](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-16, TEST-CONDITION-CONTRACT-19 |
| [PRODUCT-12](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-27 |
| [PRODUCT-13](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-21 |
| [PRODUCT-14](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-28 |
| [PRODUCT-15](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-20 |
| [PRODUCT-16](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-02, TEST-CONDITION-CONTRACT-03, TEST-CONDITION-CONTRACT-07, TEST-CONDITION-JOBS-02, TEST-CONDITION-JOBS-16, TEST-CONDITION-JOBS-17 |
| [PRODUCT-17](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-24 |
| [PRODUCT-18](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-24 |
| [PRODUCT-19](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-27 |
| [PRODUCT-20](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-14 |
| [PRODUCT-21](../traceability-matrix.md#forward-traceability-requirement-to-tests) | The stylesheet's focus ring; no server fact |
| [PRODUCT-22](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-07, TEST-CONDITION-JOBS-14 |
| [PRODUCT-23](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-JOBS-01, TEST-CONDITION-JOBS-02 |
| [PRODUCT-24](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-02, TEST-CONDITION-CONTRACT-03 |
| [PRODUCT-25](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-26 |
| [PRODUCT-26](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-01 |
| [PRODUCT-27](../traceability-matrix.md#forward-traceability-requirement-to-tests) | The stylesheet and the layout; no server fact |
| [PRODUCT-28](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-23, TEST-CONDITION-CONTRACT-13 |
| [PRODUCT-29](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-13 (a real catch); the motion itself is the browser's |
| [PRODUCT-30](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-22 |
| [PRODUCT-31](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-27 |
| [PRODUCT-32](../traceability-matrix.md#forward-traceability-requirement-to-tests) | TEST-CONDITION-CONTRACT-11, TEST-CONDITION-JOBS-07 |
