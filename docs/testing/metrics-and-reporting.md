# Metrics and reporting

> [Testing hub](README.md) · [Strategy](test-strategy.md) · [Risks](risk-register.md) · [Traceability](traceability-matrix.md) · [Quality gates](quality-gates.md) · [Architecture](test-architecture.md)

*Version 1.0.0 · last reviewed 2026-11-16*

A metric earns its place only if it changes a decision. Each one below names the decision it drives.

## What we measure

| Metric | Target | Source | Decision it drives |
|---|---|---|---|
| Mutation score per gated scope | At or above the [gate](quality-gates.md#mutation-gate); never decreasing | PIT reports | Whether `main` is releasable: a drop blocks releases ([DEVOPS-DECISION-10](../devops/decisions.md#devops-decision-10-main-gate-runs-after-merge)) |
| Quarantined flaky tests | 0 | `quarantine` tag count | Whether test reliability work jumps the queue |
| PR gate duration | Under 10 min | GitHub Actions timings | Whether to split or speed up tests |
| Feedback latency p95 per OS (PERFORMANCE-01) | Under 1 s | Planned: latency harness | Whether a release is fit to ship |
| Accessibility findings, serious and critical | 0 | Planned: axe reports; until then the manual checks | Release gate |
| Open defects by severity | 0 S1 and S2 at release | GitHub issues | Release gate |
| Escaped defects per release, by severity | Trend down | Issues labelled `escaped` | Where the test strategy or risk register is wrong |
| Defect detection percentage | Trend up | Defects found before release ÷ all defects for that release | How effective pre-release testing is |
| Time to first green | 5 of 10 within 30 min | Session sheets of people who run the course cold, and opt-in exports | Whether setup is fast enough |
| Line and branch coverage | Reported, not gated | Planned: JaCoCo | Spotting untested areas worth a closer look |

## What we refuse to measure

| Anti-metric | Why |
|---|---|
| Number of tests | Rewards tests that check nothing |
| Coverage as a target | Line coverage counts what ran, not what was verified ([TEST-DECISION-01](decisions.md#test-decision-01-mutation-score-is-the-gate-coverage-is-a-signal)) |
| Pass rate | A 100 % pass rate with weak assertions is the exact failure this product teaches people to avoid |
| Defects found per tester | Turns colleagues into competitors and rewards trivial reports |

## Where results are published

| Output | Where |
|---|---|
| Per run: test results, PIT and Playwright reports. Planned: axe reports | GitHub Actions artifacts for every run |
| Latest `main` results | A report site on GitHub Pages, built by the `publish-reports` job on every push to `main` of the public repository, once Pages is switched on |
| Release evidence | [Test summary reports](reports/README.md) committed to this folder |
| Planned: badges | Root `README.md`: build status, mutation score, accessibility status, linking to the latest reports |
