# Risk register

> [Testing hub](README.md) · [Strategy](test-strategy.md) · **Risks** · [Traceability](traceability-matrix.md) · [Quality gates](quality-gates.md) · [Architecture](test-architecture.md)

*Version 1.0.0 · last reviewed 2026-12-13 · owner: the maintainer*

## Scoring

**Likelihood (L)** and **impact (I)** are rated 1 to 5. **Score = L × I.** The score sets the minimum test treatment defined in the [test strategy, section 4](test-strategy.md#4-approach-risk-based-testing).

| Impact | Meaning for this product |
|---|---|
| 5 | Teaches the wrong lesson, loses or leaks learner data, or makes the product unusable for a whole platform |
| 4 | Blocks a learner from progressing or corrupts progress |
| 3 | Visible malfunction with a workaround |
| 2 | Cosmetic or confusing, no wrong outcome |
| 1 | Negligible |

| Likelihood | Meaning |
|---|---|
| 5 | Expected without specific controls |
| 4 | Likely; known failure pattern for this kind of code |
| 3 | Plausible |
| 2 | Unlikely |
| 1 | Rare |

## Register

Sorted by score. "Tests" links to the traceability rows and specs that cover the risk.

| ID | Risk | Type | L | I | Score | Tests | Residual |
|---|---|---|---|---|---|---|---|
| RISK-01 | Grading verdict is wrong: a caught bug is reported as escaped, or the reverse | Product | 4 | 5 | **20** | [Grading engine](test-design/grading-engine.md), [mutation gate](quality-gates.md#mutation-gate), [E2E differential check](test-design/frontend.md#end-to-end-journeys) | Low |
| RISK-02 | A planted bug is unkillable, or so obvious that a weak test catches it, so the exercise teaches nothing | Product (content) | 4 | 5 | **20** | [Content spec](test-design/content-and-lessons.md) | Low |
| RISK-04 | One-command setup fails on an OS or JDK combination, or starting from the IDE's run setting fails on one operating system | Product (installability) | 4 | 4 | **16** | [Compatibility](non-functional/compatibility.md), [CHARTER-01](exploratory/charters.md#charter-01-first-hour-as-a-new-learner), COMPATIBILITY-07 ([compatibility test conditions](non-functional/compatibility.md#test-conditions)), JOURNEY-04 ([journeys](test-design/frontend.md#end-to-end-journeys)) | Medium until learners have run it on every system |
| RISK-05 | Events are lost or lines interleave when the test JVM and the server write at once | Product (reliability) | 4 | 4 | **16** | [Event log](test-design/event-log-and-home.md#concurrent-appends) | Low, Windows medium |
| RISK-03 | A fresh clone inherits progress data, or the author's test data reaches a commit | Product (privacy, trust) | 3 | 5 | **15** | [Home resolution](test-design/event-log-and-home.md#academy-home-resolution), [isolation guard](quality-gates.md#pr-gate) | Very low |
| RISK-06 | A website open in the learner's browser reaches the localhost server and reads or changes progress (CSRF, DNS rebinding) | Product (security) | 3 | 5 | **15** | [Security](non-functional/security.md) | Low after DESIGN-CHANGE-01 |
| RISK-17 | Open in IDE opens a file outside the course, starts a program a request chose, or acts for a page that is not Kalinka's own | Product (security) | 3 | 5 | **15** | [Security](non-functional/security.md#test-conditions), [page test conditions](test-design/frontend.md#page-test-conditions), CHARTER-09 ([charters](exploratory/charters.md)) | Low; takes the 20 to 25 treatment, because it starts a program on the learner's machine |
| RISK-18 | A claim counts the wrong run: the best run is not counted, or a drop on the latest run is hidden or shown wrongly | Product (grading view) | 3 | 5 | **15** | [Skill card](test-design/server-api-and-sse.md#skill-card), TEST-CONDITION-FRONTEND-14 ([page test conditions](test-design/frontend.md#page-test-conditions)) | Low |
| RISK-07 | A test result does not reach the browser after the run, or the live stream silently stops | Product (performance) | 3 | 4 | **12** | [Performance](non-functional/performance.md), [SSE spec](test-design/server-api-and-sse.md#live-stream), TEST-CONDITION-FRONTEND-12 ([page test conditions](test-design/frontend.md#page-test-conditions)) | Medium on macOS |
| RISK-08 | Lesson ID in markdown and `@Lesson` disagree, or an ID is renamed, so progress is orphaned | Product (content) | 3 | 4 | **12** | [Content spec](test-design/content-and-lessons.md#lesson-ids) | Low |
| RISK-09 | A dependency breaks on Java 25 (for example REST Assured with an old Groovy) | Project | 3 | 4 | **12** | [Compatibility](non-functional/compatibility.md#matrix) | Low |
| RISK-10 | A corrupted or future-version log line crashes startup or loses progress | Product (robustness) | 3 | 4 | **12** | [Event log](test-design/event-log-and-home.md#format-and-tolerant-reader) | Very low |
| RISK-16 | Limited maintainer capacity lets test debt build | Project | 4 | 3 | 12 | Phasing in [test strategy, section 12](test-strategy.md#12-phasing); charters runnable by others | Medium |
| RISK-19 | Open in IDE fails and the page shows no copy line, so the learner is stuck | Product (usability) | 4 | 3 | **12** | COMPATIBILITY-08 ([compatibility test conditions](non-functional/compatibility.md#test-conditions)), TEST-CONDITION-FRONTEND-17 ([page test conditions](test-design/frontend.md#page-test-conditions)) | Low |
| RISK-11 | The UI is unusable with a keyboard or screen reader | Product (accessibility) | 3 | 3 | 9 | [Accessibility](non-functional/accessibility.md) | Low |
| RISK-12 | Engagement features drift into manipulative patterns the product bans (loss-framed streaks, guilt notifications, fake social proof) | Product (ethics) | 2 | 4 | 8 | [CHARTER-07 dark-pattern audit](exploratory/charters.md#charter-07-dark-pattern-audit), [PR template](../../.github/pull_request_template.md) | Low |
| RISK-13 | Error messages in events leak usernames or paths | Product (privacy) | 2 | 4 | 8 | [Redaction](test-design/event-log-and-home.md#redaction) | Very low |
| RISK-15 | Documentation links or IDs rot, damaging the project's credibility | Project | 4 | 2 | 8 | [Documentation gate](quality-gates.md#documentation-gate) | Very low |
| RISK-20 | A corrupt or tampered lesson video is accepted | Product (integrity) | 2 | 4 | 8 | [Security](non-functional/security.md#test-conditions) | Low |
| RISK-14 | A learner games the grader (for example, branches on the bug header) and gets credit without testing | Product (integrity) | 2 | 3 | 6 | [CHARTER-02 cheat the grader](exploratory/charters.md#charter-02-cheat-the-grader) | Accepted for v1 |
| RISK-21 | A giving link points to the wrong place | Product (trust) | 2 | 3 | 6 | [Security](non-functional/security.md#test-conditions), TEST-CONDITION-FRONTEND-21 ([page test conditions](test-design/frontend.md#page-test-conditions)) | Low |

## Planted defects for risks of 12 or more

A risk scored 12 or more passes only when its tests catch a small set of planted defects. A planted defect is a defect put into Kalinka's own code on purpose, to prove that the tests of one risk catch it ([glossary](glossary.md#project-terms)). It is not a planted bug, which is in the Shelf for learners.

- A reviewer who did not build the feature chooses the defects and plants them. The set is written down before planting and removed after the run.
- A risk passes only when its tests catch every planted defect of its set. One escape blocks the release until a test catches it.
- The examples below show the kind of defect. The set itself is not published before the run.
- Mutation testing stays for the Java code it reaches, in addition to the planted defects, never instead of them ([TEST-DECISION-11](decisions.md#test-decision-11-planted-defects-prove-the-tests-of-every-risk-of-12-or-more)).

"Planted defects" says "planned" with the step label of the [pending test list](../../academy-testkit/src/test/resources/pending-test-ids.txt) that adds the risk's tests, or "not applicable" with the reason. It says "in place" only after a set was planted and every defect of it was caught. "Mutation testing" says "in place" only where the risk's code is a mutation target today.

| Risk | Score | Planted defects | Mutation testing | Example defect |
|---|---|---|---|---|
| RISK-01 | 20 | planned, S18 | in place (the grading package of `academy-junit`) | a verdict shown by color only |
| RISK-02 | 20 | planned, S18 | in place (`academy-shelf`) | |
| RISK-04 | 16 | planned, S19 | not a mutation target | a stopped server shown as running |
| RISK-05 | 16 | planned, S18 | in place (`academy-core`) | |
| RISK-03 | 15 | planned, S18 | in place (`academy-core`) | |
| RISK-06 | 15 | planned, S18 | in place (the localhost guard in `academy-server`) | |
| RISK-17 | 15 | planned, S18 | not a mutation target | a ".." path accepted |
| RISK-18 | 15 | planned, S18 | planned, S18 (the classes that render verdict and claim text, when built) | |
| RISK-07 | 12 | planned, S18 | not a mutation target | a stale result shown as live |
| RISK-08 | 12 | planned, S18 | not a mutation target | |
| RISK-09 | 12 | not applicable: a project risk, met by the build on Java 25 | not applicable | |
| RISK-10 | 12 | planned, S18 | in place (`academy-core`) | |
| RISK-16 | 12 | not applicable: a project risk about capacity | not applicable | |
| RISK-19 | 12 | planned, S18 | not a mutation target | |

## Design change requests raised by risk analysis

| ID | Risk | Change | Status |
|---|---|---|---|
| DESIGN-CHANGE-01 | RISK-06 | The server rejects any request whose `Host` header is not `localhost` or `127.0.0.1` with the configured port, and any state-changing request without a matching `Origin` and the custom header `X-Academy-Client`. Binding to 127.0.0.1 alone does not stop a browser page from sending requests to localhost | Accepted: FUNCTIONAL-REQUIREMENT-23 and §6.4 of the [technical design](../design/technical-design.md) |
| DESIGN-CHANGE-02 | RISK-14 | Move planted-bug selection from a request header that test code can observe to a per-run Shelf port or token assigned by the extension | Deferred to post-launch; accepted risk for v1 |

## Review triggers

Re-score when: an S1 or S2 defect escapes, a new component is added, learners report a problem no risk covers, or a risk's tests are removed. Any change to a score of 12 or higher needs a pull request with the reason.
