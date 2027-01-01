# Test summary report template

> [Testing hub](../README.md) · [Quality gates](../quality-gates.md) · [Reports](README.md)

*Version 1.0.0 · last reviewed 2026-11-16 · structure based on the ISO/IEC/IEEE 29119-3 test completion report*

Copy to `docs/testing/reports/YYYY-MM-DD-<release>.md`. Fill every section; write "none" rather than deleting one.

```markdown
# Test summary report: <release name>

- Release commit: <SHA>
- Date of decision:
- Author:
- Decision: GO | GO WITH CONDITIONS | NO GO

## 1. Summary
<three sentences: what was tested, what was found, why this decision>

## 2. Exit criteria
| Criterion (from quality gates) | Status | Evidence link |
|---|---|---|
| Main and nightly gates green | | |
| Risks scored 12+ covered by passing tests | | |
| 0 open S1 and S2 defects | | |
| Mutation thresholds met | | |
| Accessibility: 0 serious/critical, manual checks done | | |
| Required charters executed | | |

## 3. Risk coverage
| Risk | Score | Tests | Result | Residual risk |
|---|---|---|---|---|

## 4. Results by level
| Level | Run | Passed | Failed | Quarantined | Notes |
|---|---|---|---|---|---|

## 5. Non-functional results
| ID | Measure | Target | Result per OS |
|---|---|---|---|
| PERFORMANCE-01 | Feedback latency p95 | < 1 s | Linux: , macOS: , Windows: |

## 6. Defects
- Found in this cycle by severity:
- Open at decision time (with justification):
- Escaped from the previous release:

## 7. Exploratory testing
| Charter | Sessions | Key findings | Sheets |
|---|---|---|---|

## 8. Deviations from the plan
<what was not tested as planned, and why>

## 9. Residual risks accepted
| Risk | Why accepted | Owner | Revisit by |
|---|---|---|---|

## 10. Conditions (if GO WITH CONDITIONS)
| Condition | Owner | Due |
|---|---|---|
```
