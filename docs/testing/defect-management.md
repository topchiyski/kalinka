# Defect management

> [Testing hub](README.md) · [Strategy](test-strategy.md) · [Risks](risk-register.md) · [Traceability](traceability-matrix.md) · [Quality gates](quality-gates.md) · [Architecture](test-architecture.md)

*Version 1.0.0 · last reviewed 2026-11-16*

Defects are GitHub issues created with the [bug report form](../../.github/ISSUE_TEMPLATE/bug_report.yml). Terms follow the ISTQB glossary: an **error** (human mistake) produces a **defect** (in code, content or docs), which may cause a **failure** (observed wrong behavior). We report failures, and fix defects.

## Lifecycle

```mermaid
stateDiagram-v2
  [*] --> Triage
  Triage --> Confirmed: reproduced
  Triage --> Closed: not a defect / duplicate
  Confirmed --> InProgress
  InProgress --> Fixed: PR merged with regression test
  Fixed --> Verified: reporter or second person confirms
  Verified --> Closed
  Fixed --> Confirmed: fix failed
```

States are labels: `status:triage`, `status:confirmed`, `status:in-progress`, `status:fixed`, `status:verified`.

## Severity

Severity is the impact on the learner, judged by this product's promise.

| Severity | Definition | Examples |
|---|---|---|
| S1 Critical | Wrong verdict, data loss or leak, or the product unusable on a whole platform | A caught bug reported as escaped; a fresh clone shows someone's progress; `./academy` fails on every Windows machine |
| S2 Major | Blocks progress or corrupts progress for some learners; no reasonable workaround | Reset loses data; an exercise impossible to complete |
| S3 Minor | Wrong or confusing behavior with a workaround | Hint names the wrong category; stale progress until reload |
| S4 Trivial | Cosmetic | Misaligned icon, typo |

## Priority

| Priority | Meaning |
|---|---|
| P1 | Fix before anything else |
| P2 | Fix in the current milestone |
| P3 | Fix when convenient |

Default mapping: S1 is P1. Other combinations are set at triage.

## Labels

`type:bug`, `severity:s1` to `severity:s4`, `priority:p1` to `priority:p3`, `area:grading`, `area:event-log`, `area:server`, `area:frontend`, `area:content`, `area:setup`, `area:docs`, `found-by:ci`, `found-by:exploratory`, `found-by:learner`, `escaped` (found after release), `flaky`.

## Regression rule

No defect is closed without a test that fails before the fix and passes after it, carrying a test condition ID added to the right spec and to the [traceability matrix](traceability-matrix.md). If a test truly can't be automated, the defect links the charter or manual check that now covers it.

## Root cause categories

Recorded on every S1 and S2 at closure: requirement gap, design defect, coding defect, content defect, test gap (a test should have caught it), environment, third-party.

Every `escaped` defect also triggers a review of the [risk register](risk-register.md): was the risk missing, under-scored, or under-tested?
