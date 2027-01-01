# Test reports

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Quality gates](../quality-gates.md) · [Metrics](../metrics-and-reporting.md) · **Reports**

*Version 1.0.0 · last reviewed 2026-11-16*

## Where the evidence is

| Evidence | Location | Retention |
|---|---|---|
| Every CI run: JUnit, PIT and Playwright reports. Planned: axe reports and latency samples | GitHub Actions run artifacts | Per GitHub's artifact retention setting |
| Latest `main` reports | GitHub Pages, the report site ([metrics](../metrics-and-reporting.md#where-results-are-published)) | Overwritten on each `main` run |
| Release test summary reports | This folder, `YYYY-MM-DD-<release>.md` | Permanent, in git |
| Exploratory session sheets | [`sessions/`](sessions/README.md) in this folder | Permanent, in git |

## Release test summary reports

Written from the [template](test-summary-report-template.md) at each release decision.

| Release | Date | Decision | Report |
|---|---|---|---|
| Public launch | planned at the first release | pending | not yet written |

Rows are added when a report is written, never pre-filled.
