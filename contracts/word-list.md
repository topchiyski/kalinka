# Word list

The one plain word Kalinka uses for each idea: in the lessons, the grader's output in the IDE, the results page, the
guides and the site. The guides' Word list page shows the Word and Meaning columns.

A build check reads this file. An old term in the Replaces column may not come back in a public file: in its prose
when Banned in says prose, and also in names, identifiers, keys and file names when it says everywhere. A row with
an empty Replaces column is a work term that stays, explained here once.

Short forms such as IDE and HTTP are not words, so they are not here: they stay on the keep list
(academy-testkit/src/test/resources/plain-names/keep-list.txt) with their full forms.

| Word | Meaning | Replaces | Banned in |
|---|---|---|---|
| planted bug | A bug put into the Shelf on purpose so your test can catch it. Testers also call this fault seeding. | variant, seeded bug | everywhere |
| hidden bug | A planted bug that is graded like the others but shown with no name and no hint. It measures whether you tested the rule or the hints. | held out | everywhere |
| caught | Your test failed with an assertion while a planted bug was running: it found the bug. | | |
| escaped | Your test passed while a planted bug was running: it let the bug through. | | |
| errored | Your test crashed instead of failing an assertion, so it did not catch the bug. | | |
| verdict | The result for one planted bug: caught, escaped or errored. | | |
| the Shelf | The small bookshop service your tests call. It runs on your machine. | | |
| bug-free Shelf | The Shelf with no planted bug. Your test must pass here before any bug is tried. | correct build, correct Shelf | prose |
| test oracle | The source of the expected result, such as the Shelf API specification. | | |
| assertion | The check in a test that fails when the answer is wrong. | | |
| flaky test | A test that passes and fails on the same code. | | |
| mutation testing | A check that a test suite catches small faults put into the code, not just that it goes green. | | |
| real incident | A true story of a bug that reached users, told at the start of a lesson. | real case | everywhere |
| theory | The short explanation in each lesson, before the worked example. | theory bite | everywhere |
| bad and good example | Two tests side by side: a weak one that lets a bug through and a strong one that catches it. | bad vs good, bad and good pair | everywhere |
| bad example | The weak test of a bad and good example, marked `@BadExample` in the code. | known weak | everywhere |
| graded against bugs | Run once on the bug-free Shelf and then once per planted bug, marked `@GradedAgainstBugs` in the code. | bug graded | everywhere |
| red test | A test that is red when you open it. You find out why, then repair it. | failure reading | everywhere |
| final project | The Orders exercises at the end of lesson 08: no names and no hints, graded against thirteen hidden bugs. | boss, cold case | everywhere |
| table of test cases | A table written before the code: for each case, the rule, the input and the expected result. | case table | prose |
| completion rules | What counts as finishing the course: every exercise green on the bug-free Shelf with every named bug caught. | mastery gate | prose |
| readiness check | Two checks that show where you start: one before the course and one inside it. | placement check | prose |
| kind of bug | The family a planted bug belongs to, shown at the start of each lesson. | bug family | prose |
| the results page | The browser page that shows your progress and each verdict, next to the IDE. | browser card, browser companion | prose |
| quality gate | A check every change to Kalinka must pass: content, grading integrity, setup, learner data and release. | product gates | prose |
| Claim | One sentence per lesson that says what you can now do. | | |
| skill card | Your claims, one per lesson, each with the bugs behind it. | | |
| clip | A short video of one step of a lesson. It teaches the same as the step's text. | | |
