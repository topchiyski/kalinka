# Performance test specification

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · **Performance** · [Security](security.md) · [Accessibility](accessibility.md) · [Compatibility](compatibility.md)

*Version 1.0.0 · last reviewed 2026-12-30 · test basis: [technical design NON-FUNCTIONAL-REQUIREMENT-2, NON-FUNCTIONAL-REQUIREMENT-6, NON-FUNCTIONAL-REQUIREMENT-7](../../design/technical-design.md) · risk: [RISK-07](../risk-register.md#register)*

Kalinka serves one learner on one machine, so throughput testing for many users would test a product we don't have. What learners feel is latency: the gap between finishing a test in the IDE and seeing the verdict in the browser. PERFORMANCE-01 will measure it, per operating system, on every push to `main`; that measurement is planned.

## Workload model

| Scenario | Shape |
|---|---|
| Typical | One exercise run every 30 to 120 seconds, 3 to 6 planted bugs each |
| Burst | The learner runs a whole lesson class: up to 20 tests within 5 seconds |
| Long-lived | Browser tab open all day, reconnects after laptop sleep |

## Test conditions

| ID | Measure | Pass criterion | Method | Automated in | Gate |
|---|---|---|---|---|---|
| PERFORMANCE-01 | Time from the listener's append to the browser rendering the verdict | p95 under 1 s, p50 under 300 ms (proposed), per OS, over 100 runs | Listener writes a high-resolution timestamp into the event; the page records `performance.now()` on render; the harness pairs them using a clock offset measured at test start | `LatencyHarness` used by `j01-first-green.spec.ts` | Main |
| PERFORMANCE-02 | Cold start: `./academy` to server ready, with dependencies already cached | Under 20 s (proposed target for NON-FUNCTIONAL-REQUIREMENT-7) | Timed step in the setup workflow | planned: `ci` / `setup-matrix` | Planned: main |
| PERFORMANCE-03 | Read-model rebuild from 10,000 events at startup | Under 2 s (proposed) | Golden synthetic log from the [test data](../test-data.md) builders | `RebuildPerformanceIT` | PR, nightly |
| PERFORMANCE-04 | Log size after a scripted full run of course 1, including 5 attempts per exercise | Under 10 MB (NON-FUNCTIONAL-REQUIREMENT-6) | A synthetic course 1 run built from the lesson catalog: 5 attempts per graded item with a lesson view before each, every bug in every attempt and every message at its 500-character limit, so the size is an upper bound | `LogFootprintIT` | Nightly |
| PERFORMANCE-05 | Overhead the listener adds to each test | Under 50 ms per test at p95 ([TEST-DECISION-09](../decisions.md#test-decision-09-listener-overhead-target-stays-50-ms)) | Same lesson tests with and without the listener registered | `ListenerOverheadIT` | Nightly |

"Proposed" values are first estimates, recorded so they can be challenged; each is confirmed or replaced after the first baseline run and the change is logged in the [decisions log](../decisions.md).

## Environment caveats

- GitHub-hosted runners are shared and noisy. A single slow run is not a failure; the criterion is the p95 over 100 runs. A breach on two consecutive `main` runs opens an S2 defect.
- macOS is the expected worst case ([RISK-07](../risk-register.md#register)): file-system notification behavior differs, which is why the design uses an explicit notify call rather than file watching.
- Results from CI are not a promise for every laptop. The machines of people who run the course cold give the real-world view.
