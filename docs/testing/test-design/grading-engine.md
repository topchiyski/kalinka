# Test design: grading engine

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Test design index](README.md)

*Version 1.0.0 · last reviewed 2026-12-11 · test basis: [technical design §6.6](../../design/technical-design.md), product scope · risks: [RISK-01](../risk-register.md#register) (score 20), [RISK-14](../risk-register.md#register)*

This is the highest-risk component in the product. It is covered at unit, component and end-to-end level, gated by mutation testing at 100 %, and attacked by charter [CHARTER-02](../exploratory/charters.md#charter-02-cheat-the-grader).

## Grading rules

These rules are the test basis. Any change to them is a design change and updates this spec first.

| Rule | Statement |
|---|---|
| GRADER-RULE-1 | An exercise is graded only if its test passes against the bug-free Shelf. Otherwise the verdict is `NOT_GRADED` with "make your test pass against the bug-free Shelf first". |
| GRADER-RULE-2 | A planted bug is `CAUGHT` only when the test fails with an assertion error (`java.lang.AssertionError` or a subclass, which includes JUnit's `AssertionFailedError` and the errors AssertJ and Hamcrest raise). |
| GRADER-RULE-3 | Any other exception, a timeout, or an assumption failure in a bug run is `ERRORED`: shown to the learner, never counted as caught. A test that crashes under a bug has not detected it. |
| GRADER-RULE-4 | A bug run that passes is `ESCAPED`, reported as a failure in the IDE with that bug's hint. |
| GRADER-RULE-5 | Hidden bugs are graded and recorded with `hidden: true` but their hints are never shown. |

## Verdict decision table

| ID | Run on the bug-free Shelf | Bug run | Verdict | IDE shows | Automated in |
|---|---|---|---|---|---|
| TEST-CONDITION-GRADER-01 | passes | assertion error | `CAUGHT` | a `CAUGHT` line; the exercise is green when every bug is caught | `GradingVerdictTest` |
| TEST-CONDITION-GRADER-02 | passes | passes | `ESCAPED` | an `ESCAPED` line with the hint; the exercise is red | `GradingVerdictTest` |
| TEST-CONDITION-GRADER-03 | fails | any | `NOT_GRADED`, bugs not run | red with the test's own failure, its message and its stack trace, next to "pass against the bug-free Shelf first" (ENGINE-REQUIREMENT-15, [FUNCTIONAL-REQUIREMENT-43](../../design/technical-design.md#3-requirements)) | `GradingVerdictTest`, `PlantedBugExtensionTest` |
| TEST-CONDITION-GRADER-04 | passes | non-assertion exception (for example a `NullPointerException` in test code) | `ERRORED` | an `ERRORED` line, "your test crashed", which does not count as a catch; the exercise is red | `GradingVerdictTest` |
| TEST-CONDITION-GRADER-05 | passes | exceeds the per-invocation time limit (10 s) | `ERRORED` | an `ERRORED` line naming the timeout; the exercise is red | `GradingVerdictTest` |
| TEST-CONDITION-GRADER-06 | passes | assumption failure | `ERRORED` | an `ERRORED` line; the exercise is red | `GradingVerdictTest` |
| TEST-CONDITION-GRADER-07 | passes, but the test never calls the Shelf | passes | `ESCAPED` for every bug | an `ESCAPED` line for every bug; the exercise is red | `PlantedBugExtensionTest` |

JUnit reports one result per exercise. Its output has one line for the bug-free Shelf, one line per bug with its verdict, and the count of bugs caught. The exercise is green only when it passes against the bug-free Shelf and every bug is caught.

## Bug delivery

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-GRADER-08 | Bug run with requests made through the default REST Assured setup, through a custom `RequestSpecification`, and through a reused spec builder | Every request carries the bug selector; the run on the bug-free Shelf carries none | `PlantedBugExtensionTest` |
| TEST-CONDITION-GRADER-09 | No server on the default address (`http://localhost:8080`) and no `academy.server.url` | The Shelf starts in process on a free port, with one info line; verdicts identical to the same exercises against the Kalinka server (differential check: both graded on `ShelfLessons`) | `InProcessShelfFallbackIT` |
| TEST-CONDITION-GRADER-10 | Another program answers on the default address, without the header `X-Academy-Identity: kalinka` | The in-process Shelf is used; exactly one warning, which names the address; no request with credentials reaches that program | `InProcessShelfFallbackIT` |

The address is checked once per test run, with one `GET /actuator/health` that carries no credentials. An explicit `academy.server.url` is used as it is and is never replaced. When the in-process Shelf is not on the classpath, one message says how to start the server, and the test fails as it does with no server; another program on the default address is then sent nothing after the check. The listener's notify goes to the same address the tests use, so it is not sent while the Shelf runs in process or when no address may be used. The run's end closes the in-process Shelf. `ShelfAddressTest` covers each case at unit level.

## Event emission

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-GRADER-11 | One exercise run with 3 bugs | Exactly one `test.finished` event; `bugs` lists the 3 IDs with verdicts identical to what the IDE reported | `AcademyListenerTest` |
| TEST-CONDITION-GRADER-12 | An example test (`example` item) or a theory check | One event, no bugs, status only | `AcademyListenerTest` |
| TEST-CONDITION-GRADER-13 | An exercise annotated as repeated | Refused before its body runs, with a message naming the lesson contract rule | `PlantedBugExtensionTest` |
| TEST-CONDITION-GRADER-14 | Exercise with 2 visible and 1 hidden bug | All three recorded; hidden has `hidden: true` and no hint in the event | `AcademyListenerTest` |
| TEST-CONDITION-GRADER-15 | A `@GradedAgainstBugs` exercise annotated `@ParameterizedTest` (ENGINE-REQUIREMENT-4, [FUNCTIONAL-REQUIREMENT-14](../../design/technical-design.md#3-requirements)) | Every invocation must pass on the bug-free Shelf (GRADER-RULE-1), and a bug counts as caught when at least one invocation fails it by assertion (GRADER-RULE-2). A row that crashes, times out or fails an assumption under a bug keeps its own ERRORED line in the printed block, even when another row catches that bug; the event keeps one verdict per bug. | `PlantedBugExtensionTest` |

## Item kinds, hidden bugs and the caught message

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-GRADER-16 | `@Lesson` with an item of type `real-incident`, `prediction` or `red-test` (ENGINE-REQUIREMENT-13, [FUNCTIONAL-REQUIREMENT-41](../../design/technical-design.md#3-requirements)) | Accepted, so the test runs; a malformed ID fails before the test runs, with a message that lists all ten types | `AcademyExtensionTest` |
| TEST-CONDITION-GRADER-17 | A red-test item with `@GradedAgainstBugs(of = "<exercise id>")` (ENGINE-REQUIREMENT-14, [FUNCTIONAL-REQUIREMENT-42](../../design/technical-design.md#3-requirements)) | Graded against the exercise's bugs; the printed block, the failure text and the event name the red-test item; no event names the exercise | `PlantedBugExtensionTest`, `AcademyListenerTest` |
| TEST-CONDITION-GRADER-18 | An item whose bugs are all hidden (ENGINE-REQUIREMENT-16, [FUNCTIONAL-REQUIREMENT-44](../../design/technical-design.md#3-requirements)) | Graded like any other item; the printed block and the failure text show the counts only, no bug line | `PlantedBugExtensionTest` |
| TEST-CONDITION-GRADER-19 | A hidden bug whose listing also carries a description, a category and a hint (ENGINE-REQUIREMENT-17, [FUNCTIONAL-REQUIREMENT-45](../../design/technical-design.md#3-requirements)) | Every printed line, the failure text and the event show its ID only: no description, category or hint | `PlantedBugExtensionTest`, `AcademyListenerTest` |
| TEST-CONDITION-GRADER-20 | A bug caught by an assertion with a message (ENGINE-REQUIREMENT-18, [FUNCTIONAL-REQUIREMENT-46](../../design/technical-design.md#3-requirements)) | The printed block shows the assertion message on that bug's line, and the event carries it as `failure`, truncated and masked like `error.message`; the IDE still shows one result per exercise. A hidden bug shows no message, in the printed block or in the event. | `PlantedBugExtensionTest`, `AcademyListenerTest` |
| TEST-CONDITION-GRADER-21 | The item key in a printed line, such as `rest-assured/08-maintainable-suites-and-final-project/red-test-1` | Named in words with its lesson, its kind and its number ("Lesson 08, red test 1"), the key's hyphens read as spaces; a key of another form is printed as it is | `FeedbackTest` |

## The Shelf and its bugs

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-SHELF-01 | Bug-free Shelf | Every endpoint behaves as its documented contract | `ServerShelfContractTest`, `InProcessShelfContractTest` |
| TEST-CONDITION-SHELF-02 | Each bug | Changes exactly the documented behavior and nothing else (all other contract checks still pass under that bug) | `ShelfBugContractTest`, `InProcessShelfContractTest` |
| TEST-CONDITION-SHELF-03 | Unknown bug ID | `400` with a message; never silently falls back to the correct behavior | `ShelfBugContractTest`, `InProcessShelfContractTest` |

Both servers of the Shelf, the Kalinka server and the in-process one on the JDK HTTP server, run the same `ShelfContract` checks.

TEST-CONDITION-SHELF-02 is what keeps a planted bug fair: a bug that also breaks unrelated endpoints would be caught by accident, which inflates catch rates and teaches nothing.

## Mutation testing

Gate: 100 % on the grading package ([mutation gate](../quality-gates.md#mutation-gate)). Mutants that matter most here: negated conditions in GRADER-RULE-2 and GRADER-RULE-3 (would credit crashes), removed bug header (would grade against the bug-free Shelf twice), and boundary changes on the time limit.

## Known limitation

A learner's test can read the bug selector and branch on it ([RISK-14](../risk-register.md#register)). Accepted for v1; [DESIGN-CHANGE-02](../risk-register.md#design-change-requests-raised-by-risk-analysis) moves selection out of the learner's reach. Charter [CHARTER-02](../exploratory/charters.md#charter-02-cheat-the-grader) explores this and other ways to game the grader.

Two test JVMs that grade against the same server at the same time can disturb each other: they share the Shelf's data, so a reset or a change made by one reaches the other's test.
