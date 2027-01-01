# How Kalinka is tested

> **Testing hub** · [Strategy](test-strategy.md) · [Risks](risk-register.md) · [Traceability](traceability-matrix.md) · [Quality gates](quality-gates.md) · [Architecture](test-architecture.md)

Kalinka grades a learner's test by the bugs it catches, not by whether it goes green. We hold our own code to the same bar:

- **Our tests are graded the same way.** Mutation testing runs on the core modules and the grading engine, and the build fails if the mutation score drops below its gate. A green suite that kills no mutants doesn't count here either.
- **Every planted bug in every course is proven.** A reference solution must catch all of an exercise's bugs, and the deliberately weak "bad" example must miss at least one. An exercise that can't fail, or can't be passed, never ships.
- **Every risk is traced to a test that runs in CI.** The [traceability matrix](traceability-matrix.md) is checked by a build test, so it can't quietly rot.
- **What we don't test is written down,** with the reason, in the [strategy](test-strategy.md#10-what-we-deliberately-do-not-do).

**Status:** these documents describe the design. A test that is not automated yet is listed in the [pending ledger](../../academy-testkit/src/test/resources/pending-test-ids.txt), or its row says planned.

All documents in this folder are living documents: each one states its version and last review date, and changes go through pull requests like code.

---

## Document map

```mermaid
flowchart TD
  HUB["Testing hub<br/>(this page)"] --> STRAT["Test strategy"]
  STRAT --> RISK["Risk register"]
  STRAT --> ARCH["Test architecture"]
  STRAT --> GATES["Quality gates"]
  RISK --> TRACE["Traceability matrix"]
  TRACE --> TD["Test design specs"]
  TRACE --> NF["Non-functional specs"]
  TRACE --> EX["Exploratory charters"]
  GATES --> REP["Test reports"]
  TD --> DATA["Test data"]
  GATES --> DEF["Defect management"]
  GATES --> MET["Metrics"]
  STRAT --> DEC["Test decisions log"]
```

| Document | Answers the question | Read it when |
|---|---|---|
| [Test strategy](test-strategy.md) | How do we decide what to test, at which level, and how deeply? | First, always |
| [Risk register](risk-register.md) | What can hurt learners most, and what protects against it? | Before adding or cutting tests |
| [Traceability matrix](traceability-matrix.md) | Which requirement and risk does each test protect? | Reviewing coverage of a feature |
| [Quality gates](quality-gates.md) | What must pass before a merge, a release, a lesson? | Opening a pull request |
| [Test architecture](test-architecture.md) | Where do tests live, how are they named, which tools? | Writing your first test |
| [Test design specs](test-design/README.md) | Which test conditions exist per component, derived with which technique? | Implementing or reviewing a component |
| [Non-functional specs](non-functional/performance.md) | Performance, [security](non-functional/security.md), [accessibility](non-functional/accessibility.md), [compatibility](non-functional/compatibility.md) | Changing anything users feel |
| [Exploratory charters](exploratory/charters.md) | What do humans test that scripts can't? | Before a release |
| [Defect management](defect-management.md) | How bugs are reported, rated, fixed and prevented from returning | Filing or triaging an issue |
| [Metrics and reporting](metrics-and-reporting.md) | What we measure, what we refuse to measure, where results are published | Reading a dashboard |
| [Test data](test-data.md) | Fixtures, builders, and why no real learner data ever enters the repo | Writing a test that needs data |
| [Test reports](reports/README.md) | Where every run's evidence lives, plus release summary reports | Judging a release |
| [Test decisions log](decisions.md) | Why the approach is the way it is | Disagreeing with the approach |
| [Glossary](glossary.md) | What exactly we mean by "defect", "caught", "hidden bug" | Any time a term is unclear |

## Five-minute tour

1. Read the [strategy summary](test-strategy.md#1-summary).
2. Scan the [top risks](risk-register.md#register) (score 15 and above).
3. Pick one risk and follow its links: risk → [traceability row](traceability-matrix.md) → test design spec → the test class in the code.
4. Open the latest [test reports](reports/README.md).

## IDs in these documents

Every ID is written in whole words, then a number. A test cites its test condition with `@TestCase`, and a build test checks that every ID cited is defined.

| ID | What it names | Defined in |
|---|---|---|
| `TEST-CONDITION-<area>-<number>` | A test condition of one area, such as `TEST-CONDITION-GRADER-03` | The [test design specs](test-design/README.md) |
| `FUNCTIONAL-REQUIREMENT-<number>`, `NON-FUNCTIONAL-REQUIREMENT-<number>` | What the product must do, and how well | [Technical design, section 3](../design/technical-design.md#3-requirements) |
| `ENGINE-REQUIREMENT-<number>` | A rule the grading engine keeps for lesson authors | Quoted in the technical design's requirements |
| `GRADER-RULE-<number>` | How a verdict is decided | [Grading engine spec](test-design/grading-engine.md#grading-rules) |
| `LESSON-RULE-<number>` | A rule every lesson file meets | [Content spec](test-design/content-and-lessons.md) |
| `PRODUCT-<number>` | A product requirement | [Traceability matrix](traceability-matrix.md) |
| `RISK-<number>`, `DESIGN-CHANGE-<number>` | A product risk, and a design change made because of one | [Risk register](risk-register.md) |
| `SECURITY-<number>`, `THREAT-<number>` | A security test condition, and the threat it answers | [Security spec](non-functional/security.md) |
| `PERFORMANCE-<number>`, `ACCESSIBILITY-<number>`, `COMPATIBILITY-<number>` | A non-functional test condition | The [non-functional specs](non-functional/performance.md) |
| `JOURNEY-<number>` | An end-to-end journey through the browser | [Front end spec](test-design/frontend.md#end-to-end-journeys) |
| `CHARTER-<number>` | An exploratory testing charter | [Charters](exploratory/charters.md) |
| `TEST-DECISION-<number>` | A decision about how we test | [Test decisions log](decisions.md) |
| `DEVOPS-DECISION-<number>`, `SUPPLY-CHAIN-<number>` | A decision about the pipeline, and a supply chain threat | [DevOps decisions](../devops/decisions.md), [supply chain](../devops/supply-chain.md) |

## Running the tests

| What | Command |
|---|---|
| Fast feedback (unit and component) | `./mvnw test` |
| Full backend verification (adds integration, contract, architecture rules) | `./mvnw verify` |
| Mutation testing on the gated modules | `./mvnw -Pmutation verify` |
| Course content checks (lesson contract, planted-bug proofs) | `./mvnw -pl courses/api-rest-assured -am -Pcontent verify` |
| Browser tests of today's pages (contributors only, needs Node). Planned: the end-to-end journeys, the accessibility scan and visual regression | Playwright Test in `browser-tests/` |

Learners never need Node. Page tests run in `./mvnw test`; only contributors who change Kalinka's own browser tests need Node; see [test architecture](test-architecture.md#frontend).

## Related

- Technical design: [`../design/technical-design.md`](../design/technical-design.md)
- Pull request checklist: [`../../.github/pull_request_template.md`](../../.github/pull_request_template.md)
- Bug report form: [`../../.github/ISSUE_TEMPLATE/bug_report.yml`](../../.github/ISSUE_TEMPLATE/bug_report.yml)

*Version 1.0.0 · last reviewed 2026-12-30*
