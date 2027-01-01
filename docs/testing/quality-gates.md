# Quality gates

> [Testing hub](README.md) · [Strategy](test-strategy.md) · [Risks](risk-register.md) · [Traceability](traceability-matrix.md) · **Quality gates** · [Architecture](test-architecture.md)

*Version 1.0.0 · last reviewed 2026-12-30*

Every gate is a GitHub Actions job. A gate either passes or blocks; nobody overrides one by hand. When a gate is wrong, the fix is a pull request to the gate, with the reason recorded in the [decisions log](decisions.md).

## Pipeline

```mermaid
flowchart LR
  PR["Pull request"] --> PRG["PR gate<br/>target under 10 min"]
  PRG -->|merge| MAIN["main"]
  MAIN --> MAING["Main gate<br/>3 OSes, browser tests, mutation"]
  NIGHT["Nightly schedule"] --> NIGHTG["Nightly gate<br/>all content proofs, slow checks"]
  MAING --> REL{"Release gate<br/>exit criteria"}
  NIGHTG --> REL
  REL -->|GO| TAG["Tagged release"]
```

## PR gate

Runs on every pull request, Ubuntu, JDK 25. Target duration: under 10 minutes; a slower gate is treated as a defect.

| Check | What it proves | Spec |
|---|---|---|
| Compile | The code compiles, and broken Javadoc stops it | [Test architecture](test-architecture.md) |
| Unit and component tests | Logic per module | [Test design specs](test-design/README.md) |
| Contract tests | Event and API formats hold, checked in Java | [Server spec](test-design/server-api-and-sse.md), [frontend spec](test-design/frontend.md) |
| Architecture rules | Module boundaries hold | [Architecture rules](test-architecture.md#architecture-rules) |
| Isolation guard | No learner data tracked in git (TEST-CONDITION-ISOLATION-01, TEST-CONDITION-ISOLATION-02) | [Isolation guard](test-design/event-log-and-home.md#isolation-guard) |
| Security unit tests | Localhost guard (SECURITY-02 to SECURITY-05), path containment (SECURITY-06, SECURITY-07). Planned: sanitized rendering (SECURITY-08) | [Security spec](non-functional/security.md) |
| Content checks on every lesson | Lesson contract and planted-bug proofs | [Content spec](test-design/content-and-lessons.md) |
| Page tests | The logic and the words of the pages, in Java | [Frontend spec](test-design/frontend.md) |
| Documentation gate | Links resolve, IDs consistent | [Documentation gate](#documentation-gate) |

## Main gate

Runs on every push to `main`. The setup matrix and the browser tests run on Ubuntu, macOS and Windows; the other checks that exist, the mutation gate among them, run on Ubuntu.

| Check | What it proves | Spec |
|---|---|---|
| Everything in the PR gate | | |
| Integration tests (Maven Failsafe) | Real processes, real files, real HTTP | [Event log](test-design/event-log-and-home.md), [server](test-design/server-api-and-sse.md) |
| Mutation gate | Tests actually detect faults | [Mutation gate](#mutation-gate) |
| Setup matrix and fresh-clone job | One command works; fresh clone is empty (COMPATIBILITY-01, TEST-CONDITION-ISOLATION-03) | [Compatibility](non-functional/compatibility.md) |
| Browser tests | Today's pages work in a real browser | [Frontend spec](test-design/frontend.md) |
| Planned: end-to-end journeys JOURNEY-01 to JOURNEY-03 | The learner loop works across processes | [Frontend spec](test-design/frontend.md#end-to-end-journeys) |
| Planned: latency measurement PERFORMANCE-01 | p95 under 1 s per OS | [Performance](non-functional/performance.md) |
| Planned: accessibility scan ACCESSIBILITY-01 | 0 serious or critical axe findings | [Accessibility](non-functional/accessibility.md) |
| Planned: visual regression | Three screens unchanged unless intended | [Frontend spec](test-design/frontend.md#visual-regression) |

## Nightly gate

| Check | Why nightly |
|---|---|
| Planted-bug proofs for every lesson, not only changed ones | Catches a Shelf change that silently breaks an old exercise |
| Rebuild time, log footprint and listener overhead (PERFORMANCE-03 to PERFORMANCE-05) | Long-running |

Planned, with no job yet: a dependency vulnerability scan (SECURITY-09), because new CVEs appear without code changes; and extended compatibility (COMPATIBILITY-03 to COMPATIBILITY-05), because its checks are slow and need a prepared machine.

## Mutation gate

Mutation testing with PIT (`pitest-maven` with the JUnit Jupiter plugin), on the code where a wrong result is most expensive.

| Scope | Threshold | Why |
|---|---|---|
| `academy-junit` grading package and `ShelfAddress`, which decides where graded requests go | 100 % | Decides every verdict ([RISK-01](risk-register.md#register)) |
| `academy-core` | 95 % | Owns all learner data ([RISK-05](risk-register.md#register), [RISK-10](risk-register.md#register)) |
| `academy-server` localhost guard's filter (the read model is not gated yet) | 100 % | Progress figures and security checks |
| `academy-server` diagnose command: what goes in a bundle, the masking and the allowed folders, by its own tests | 95 % | What a person sends about their own computer ([RISK-13](risk-register.md#register)) |
| `academy-server` opening files in the IDE: the path checks, the launcher, the finder and the controller, by their own tests | 90 % | Starts a program on the learner's computer and must open only a course file ([RISK-17](risk-register.md#register)) |
| `academy-server` pages built on the server: the header and menu models, Today's next item and the page controller, by their own tests | 90 % | What every page shows the learner, and the next item Today points to |
| `academy-shelf`: the Shelf's handler, its planted bugs and its JDK HTTP server | 95 % | Every answer a lesson is graded against |
| `academy-shelf`: the localhost guard's rules, a gate of their own | 100 % | The guard's security decisions; a regression there must not pass under the module's score |

`ASSUMPTION:` thresholds are starting values. After the first baseline, each is set to the measured score rounded down to the nearest 5, and only ever raised. Surviving mutants are reviewed: each is killed, or marked equivalent with a comment in the module's `pom.xml`. See [TEST-DECISION-01](decisions.md#test-decision-01-mutation-score-is-the-gate-coverage-is-a-signal).

## Documentation gate

| Check | Tool |
|---|---|
| Every relative link and heading anchor in `docs/` and `courses/` resolves | lychee in offline mode (relative links only) |
| Traceability rules 1 to 4 | `DocsConsistencyTest`, see [traceability](traceability-matrix.md#how-this-matrix-is-verified) |
| Every document in `docs/testing/` has a version and review date line | `DocsConsistencyTest` |

## Release gate (exit criteria)

A release is **GO** only when all of these hold. The evidence goes into the [test summary report](reports/test-summary-report-template.md).

1. Main and nightly gates green on the release commit.
2. Every risk scored 12 or higher has its linked tests passing ([backward traceability](traceability-matrix.md#backward-traceability-risk-to-tests)).
3. Zero open S1 and S2 defects ([severity](defect-management.md#severity)).
4. Mutation thresholds met.
5. Accessibility: 0 serious or critical automated findings, and manual checks ACCESSIBILITY-02 and ACCESSIBILITY-03 done for any changed screen.
6. The [exploratory charters](exploratory/charters.md) due before the release executed, with session sheets filed.
7. Any residual risk accepted in writing in the summary report.

Outcomes: **GO**, **GO WITH CONDITIONS** (conditions, owner and due date listed), or **NO GO**.

## Definition of done

**For code:**
- Tests at the level the [risk register](risk-register.md) demands, with test condition IDs in the display names.
- New test conditions added to the right spec and to the [traceability matrix](traceability-matrix.md).
- PR gate green; no new surviving mutants in gated packages without review.
- Pull request checklist completed ([template](../../.github/pull_request_template.md)).

**For a lesson:**
- Lesson contract checks pass ([content spec](test-design/content-and-lessons.md#lesson-contract-checks)).
- Reference solution catches every bug; bad example misses at least one; hint names it.
- A second person ran the exercise cold and filed a short [session sheet](exploratory/session-sheet-template.md).

## Flaky tests

1. A test that fails and then passes on the same commit is flaky. It is not retried automatically ([TEST-DECISION-04](decisions.md#test-decision-04-no-automatic-retries)).
2. It is moved to the `quarantine` tag within one working day, a `flaky` issue is opened with the failing run linked, and the quarantined suite still runs and reports, but does not block.
3. Fix or delete within 7 days. A quarantined test protecting a risk scored 15 or higher blocks the next release until fixed.
4. The quarantine count is a published [metric](metrics-and-reporting.md); its target is zero.
