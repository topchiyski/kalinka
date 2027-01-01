# Test strategy

> [Testing hub](README.md) · **Strategy** · [Risks](risk-register.md) · [Traceability](traceability-matrix.md) · [Quality gates](quality-gates.md) · [Architecture](test-architecture.md)

*Version 1.0.0 · last reviewed 2026-12-29 · owner: the maintainer · basis: ISO/IEC/IEEE 29119-3 structure, ISTQB CTAL-TM risk-based testing*

## 1. Summary

Kalinka's whole promise is a correct verdict: "your test caught this bug" or "this bug escaped". A wrong verdict teaches the wrong lesson and destroys trust in one run, so **the grading engine and the course content get the deepest testing in the project**. Second come the things that make or break the first hour: one-command setup on three operating systems, and a fresh clone that starts with zero progress. Third is the feedback loop to the browser, which must stay under one second. Everything else is tested in proportion to its [risk score](risk-register.md).

Test effort follows one rule: **depth is set by the risk register, not by a coverage number.**

## 2. Scope

**Test items** (the things under test):

| Item | Description | Design reference |
|---|---|---|
| `academy-core` | Event log, academy-home resolution, redaction | [Technical design §6.1 to 6.3](../design/technical-design.md) |
| `academy-junit` | `@Lesson`, listener, `PlantedBugExtension`, in-process Shelf fallback | [Technical design §6.6](../design/technical-design.md) |
| `academy-shelf` | System under test, the Shelf, with its planted bugs | [Technical design §5, §6.4](../design/technical-design.md) |
| `academy-server` | Serves the Shelf; ingestion, read model, REST API, SSE, static UI | [Technical design §5, §6.4](../design/technical-design.md) |
| Frontend | Server-built pages (Thymeleaf templates with htmx): the version 1 screens | Product scope |
| Course content | Lessons, exercises, planted bugs, solutions, hints | [Lesson contract checks](test-design/content-and-lessons.md#lesson-contract-checks) |
| Setup | `./academy`, `academy.cmd`, IntelliJ run configuration | [Technical design FUNCTIONAL-REQUIREMENT-1](../design/technical-design.md) |
| Documentation | This folder, lesson markdown, links | [Quality gates](quality-gates.md) |

**Out of scope:** IntelliJ itself, the JDK, GitHub Actions infrastructure, third-party libraries beyond the way we use them, and learners' own machines beyond the [compatibility matrix](non-functional/compatibility.md).

## 3. Quality goals

Derived from the product promise and mapped to ISO/IEC 25010 quality characteristics.

| Characteristic | What it means here | Primary evidence |
|---|---|---|
| Functional correctness | Every verdict (caught, escaped, passed, failed) is right | [Grading engine spec](test-design/grading-engine.md), mutation score |
| Reliability | No event is lost or corrupted; startup never fails because of data | [Event log spec](test-design/event-log-and-home.md) |
| Security | No website or other process can read or change a learner's data through the localhost server | [Security spec](non-functional/security.md) |
| Installability and compatibility | One command works on Linux, macOS and Windows with JDK 25 | [Compatibility spec](non-functional/compatibility.md) |
| Performance efficiency | IDE run to browser update under 1 s at p95 | [Performance spec](non-functional/performance.md) |
| Usability and accessibility | WCAG 2.2 level AA for the version 1 screens; clear verdicts | [Accessibility spec](non-functional/accessibility.md) |
| Maintainability | Module boundaries enforced; tests readable and fast | [Test architecture](test-architecture.md) |
| Learning effectiveness | Exercises teach what they claim | [Content spec](test-design/content-and-lessons.md) |

## 4. Approach: risk-based testing

1. Every product and project risk lives in the [risk register](risk-register.md) with likelihood × impact (1 to 5 each).
2. The score sets the minimum treatment:

| Score | Treatment |
|---|---|
| 20 to 25 | Automated at two levels or more, mutation-tested, in the PR gate, plus an exploratory charter, and its tests catch every planted defect of its set ([planted defects](risk-register.md#planted-defects-for-risks-of-12-or-more)) |
| 12 to 19 | Automated at one level or more, in the PR or main gate, and its tests catch every planted defect of its set ([planted defects](risk-register.md#planted-defects-for-risks-of-12-or-more)) |
| 6 to 11 | Automated where cheap, otherwise covered by a charter or review |
| 1 to 5 | Accepted, documented, revisited at each release |

3. Every risk links to its test conditions in the [traceability matrix](traceability-matrix.md). A risk without a linked test or an explicit acceptance fails review.
4. RISK-17, Open in IDE, scores 15 but takes the 20 to 25 treatment (two levels, planted defects and a security charter), because it starts a program on the learner's machine.

## 5. Test levels

| Level | Scope | Tools | Runs in |
|---|---|---|---|
| Unit | One class or function, no I/O except `@TempDir` | JUnit (Jupiter, version managed by Spring Boot 4), AssertJ, jqwik (property-based) | PR gate |
| Component | One module through its public API: Spring slices, extension behavior, the server-built pages | Spring Boot Test (Spring MVC page tests of the server-built pages), JUnit Platform Launcher | PR gate |
| Contract | The event format and the REST API agree across all producers and consumers | JSON Schema validation in the Java tests | PR gate |
| Integration | Real processes and files: two JVMs on one log, server plus listener, SSE over HTTP | JUnit (Jupiter, version managed by Spring Boot 4) with Maven Failsafe, process builder | Main gate |
| System (end to end) | The learner journey: start, run a lesson test, see the browser update | Playwright Test with TypeScript driving the browser, JUnit Platform Launcher driving the lesson test | Main gate, 3 OSes |
| Acceptance | Real learners reach first green and finish course 1 | People who did not write the course run it cold and file [session sheets](exploratory/session-sheet-template.md) | From the launch on |

The suite is deliberately bottom-heavy: the grading logic and the event log are fully specified at unit and component level, where tests are fast and failures point at one line. End-to-end tests cover only the [five journeys](test-design/frontend.md#end-to-end-journeys) that prove the risky integration points. See [decision TEST-DECISION-05](decisions.md#test-decision-05-thin-end-to-end-layer).

## 6. Test types

| Type | Applied to | Spec |
|---|---|---|
| Functional | All test items | [Test design specs](test-design/README.md) |
| Mutation testing | `academy-core`, the `academy-junit` grading package, the localhost guard's filter in `academy-server`, `academy-shelf` (the Shelf and the guard's rules), and the classes that render verdict and claim text (when built) | [Quality gates](quality-gates.md#mutation-gate) |
| Property-based | Event log reader, home resolution, redaction | [Event log spec](test-design/event-log-and-home.md) |
| Architecture rules | Module dependencies (for example, `academy-core` never depends on Spring) | [Test architecture](test-architecture.md#architecture-rules) |
| Performance | Feedback latency, cold start, log rebuild | [Performance spec](non-functional/performance.md) |
| Security | Localhost attack surface, path handling, dependencies | [Security spec](non-functional/security.md) |
| Accessibility | The version 1 screens | [Accessibility spec](non-functional/accessibility.md) |
| Compatibility | OS × JDK × browser engines | [Compatibility spec](non-functional/compatibility.md) |
| Visual regression | The version 1 screens, light | [Frontend spec](test-design/frontend.md#visual-regression) |
| Content testing | Every lesson and exercise | [Content spec](test-design/content-and-lessons.md) |
| Documentation testing | Links, IDs, matrix completeness | [Quality gates](quality-gates.md#documentation-gate) |
| Exploratory | First-hour experience, grader cheating, data abuse | [Charters](exploratory/charters.md) |
| Ethics review | Engagement mechanics against the banned-mechanics list | [Charter CHARTER-07](exploratory/charters.md#charter-07-dark-pattern-audit) |

## 7. The test oracle problem

A product that grades tests needs an oracle for its own grades. Four independent oracles cover it:

1. **Reference solution:** for every exercise, a hidden reference test must pass on the bug-free Shelf and catch every planted bug.
2. **Bad example:** the lesson's bad example must pass on the bug-free Shelf and miss at least one planted bug, and the hint shown for that bug must be displayed with its category from the planted-bug catalog. This proves the bugs are not trivially caught.
3. **Mutation testing of the grader:** mutants injected into the grading engine must be killed by its own tests, so the code that judges learners' tests is itself judged.
4. **Differential check:** the end-to-end suite asserts that the IDE result tree and the results page report the same verdict for the same run. Two independent renderings of one event must agree.

Details: [grading engine spec](test-design/grading-engine.md), [content spec](test-design/content-and-lessons.md).

## 8. Automation and manual testing

Automation covers everything that can be checked mechanically and repeated. Humans cover what scripts can't judge: whether the first hour feels clear, whether a hint teaches, whether the UI nudges honestly. That work is planned as session-based exploratory testing with written [charters](exploratory/charters.md) and [session sheets](exploratory/session-sheet-template.md), so it produces evidence, not anecdotes.

Architecture, naming, tools and folder layout: [test architecture](test-architecture.md).

## 9. Environments, data, gates, defects, metrics

| Topic | Where |
|---|---|
| Environments | GitHub Actions runners (Ubuntu, macOS, Windows) with Temurin JDK 25; local dev profile per [technical design §6.1](../design/technical-design.md) |
| Test data | [Test data](test-data.md) |
| Entry, exit and suspension criteria | [Quality gates](quality-gates.md) |
| Defects | [Defect management](defect-management.md) |
| Metrics and reporting | [Metrics and reporting](metrics-and-reporting.md) |

## 10. What we deliberately do not do

| We don't | Because |
|---|---|
| Chase a line-coverage target | Coverage shows what ran, not what was checked. It is a signal at most, so we gate on mutation score instead ([TEST-DECISION-01](decisions.md#test-decision-01-mutation-score-is-the-gate-coverage-is-a-signal)) |
| Retry failing tests until green | A retry hides exactly the timing defects this product is most exposed to. Flaky tests are quarantined and fixed ([TEST-DECISION-04](decisions.md#test-decision-04-no-automatic-retries)) |
| Use Testcontainers or a test database | There is no database; the persistence layer is a file. Real files in `@TempDir` are the honest test double ([TEST-DECISION-02](decisions.md#test-decision-02-no-testcontainers)) |
| Load-test for many users | One learner per machine by design. Concurrency between two local writers is the real load, and it is tested |
| Count tests as a KPI | Test count rewards writing tests that check nothing |
| Build a large UI end-to-end suite | Logic is tested where it lives; end to end proves only the integration points |
| Test IntelliJ, the JDK or GitHub | Not ours. We test our assumptions about them in the [compatibility matrix](non-functional/compatibility.md) |

## 11. Roles

| Role | Who | Responsibilities |
|---|---|---|
| Test manager and SDET | The maintainer, working with an AI coding assistant | Test strategy, risk register, gates, grading engine tests, release decisions; component, visual and accessibility tests for the UI |
| Contributors | Outside contributors: welcome, none planned | Tests for their code per [quality gates](quality-gates.md#definition-of-done); lesson authors run the content checks |
| Acceptance testers | People who did not write the course | Real-use feedback in [session sheets](exploratory/session-sheet-template.md) |

## 12. Phasing

Testing assets are built with the code they test, never ahead of it. Phases follow the product milestones.

| Phase | By | Testing work |
|---|---|---|
| 1 | End of the walking skeleton milestone | Unit and integration tests for event log and home resolution; isolation guard; fresh-clone job on 3 OSes; documentation gate; latency measurement harness |
| 2 | End of the planted-bug engine and content linter milestone | Grading engine specs and tests; mutation gate; content checks (reference and bad example proofs) |
| 3 | Course 1 complete | Security tests; reset and progress model tests; exploratory charters CHARTER-01 to CHARTER-04 |
| 4 | End of the browser polish milestone | Frontend component, visual regression, accessibility and end-to-end journeys |
| 5 | Public launch | Release test summary report for public launch |

## 13. Assumptions and residual risks of this strategy

- `ASSUMPTION:` One maintainer working with an AI coding assistant; outside contributors are welcome, none are planned. The mutation gate thresholds are starting values, recalibrated after the first baseline (see [metrics](metrics-and-reporting.md)).
- `ASSUMPTION:` GitHub-hosted macOS and Windows runners are available on the free tier for a public repository. `UNVERIFIED:` current minute limits; check before relying on the full matrix on every push.
- Residual risk: exploratory coverage depends on how much time the maintainers have. Mitigation: charters are written so learners and collaborators can run them.
- Residual risk: real IntelliJ behavior (run configurations, test runner) is only checked manually; see [compatibility](non-functional/compatibility.md#manual-checks).

## 14. Review

This test strategy is reviewed at every release, after every escaped S1 or S2 defect, and when a risk score changes by 5 or more. Change history lives in git.
