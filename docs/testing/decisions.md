# Test decisions log

> [Testing hub](README.md) · [Strategy](test-strategy.md) · [Risks](risk-register.md) · [Traceability](traceability-matrix.md) · [Quality gates](quality-gates.md) · [Architecture](test-architecture.md)

*Version 1.0.0 · last reviewed 2026-12-19*

Decisions about how the product is tested, with the alternatives rejected. Product and architecture decisions live in the [technical design decision log](../design/technical-design.md).

## TEST-DECISION-01 Mutation score is the gate, coverage is a signal

- **Decision:** gate `main` on PIT mutation score for the grading engine, `academy-core` and server guards, after merge ([DEVOPS-DECISION-10](../devops/decisions.md#devops-decision-10-main-gate-runs-after-merge)); a drop blocks releases; line and branch coverage, once reported (planned), gates nothing.
- **Rejected:** a line-coverage threshold.
- **Why:** coverage measures what executed, not what was checked. A product that teaches "green isn't enough" can't gate itself on a number that green tests inflate.

## TEST-DECISION-02 No Testcontainers

- **Decision:** integration tests use real files in `@TempDir` and real local processes.
- **Rejected:** Testcontainers or an embedded database.
- **Why:** there is no database. The persistence layer is a file, so the real file system is the most faithful environment available, and it costs nothing to start.

## TEST-DECISION-03 Test condition IDs in test names

- **Decision:** every automated test carries its condition ID in its display name (`@TestCase` in Java, title prefix in Playwright).
- **Rejected:** a separate mapping file.
- **Why:** a failing CI run then names the spec and the risk directly, and `DocsConsistencyTest` can check both directions.

## TEST-DECISION-04 No automatic retries

- **Decision:** failing tests are never re-run automatically to get a green build; flaky tests are quarantined and fixed under the [flaky test policy](quality-gates.md#flaky-tests).
- **Rejected:** Surefire `rerunFailingTestsCount`, Playwright `retries`.
- **Why:** the riskiest code here is concurrent and timing-sensitive. A retry turns a real race condition into a green build.

## TEST-DECISION-05 Thin end-to-end layer

- **Decision:** five end-to-end journeys (JOURNEY-01 to JOURNEY-05); all other behavior tested at the lowest level that can see it.
- **Rejected:** a broad UI suite.
- **Why:** end-to-end tests are slow and fail far from the defect. They earn their cost only where the risk is in the integration itself: test JVM to file to server to browser.

## TEST-DECISION-06 Documentation is tested

- **Decision:** links and test condition IDs in the docs are build inputs, checked by lychee and `DocsConsistencyTest`.
- **Rejected:** periodic manual review only.
- **Why:** an unchecked traceability matrix is out of date within weeks. Here it fails the build instead.

## TEST-DECISION-07 WCAG 2.2 AA, automated plus manual

- **Decision:** target level AA; axe on every push to `main` (planned), keyboard and screen-reader checks per release.
- **Rejected:** automated scanning alone.
- **Why:** automated rules find only a part of accessibility problems; announcements and focus behavior need a human.

## TEST-DECISION-08 Fixtures are the only tracked event logs

- **Decision:** the isolation guard rejects every tracked `*.jsonl` file except in the two fixture folders, and fixtures carry a header line.
- **Rejected:** a different file extension for fixtures; no exemption at all.
- **Why:** fixtures must be real files in the real format to be honest test data, while any other tracked event log is a privacy defect. The exemption is narrow, explicit, and itself tested ([TEST-CONDITION-ISOLATION-01](test-design/event-log-and-home.md#isolation-guard)).

## TEST-DECISION-09 Listener overhead target stays 50 ms

- **Decision:** the PERFORMANCE-05 target stays at p95 under 50 ms per test, confirmed. The first baseline (Windows 11) was p95 about 1 ms, both with the server up and with the server down.
- **Rejected:** lowering the target to the measured value.
- **Why:** CI runners are slower and noisier than a developer machine; 50 ms keeps headroom there while still catching a listener that blocks on the network or the file lock ([PERFORMANCE-05](non-functional/performance.md)).

## TEST-DECISION-10 Browser tests use Playwright Test with TypeScript

- **Decision:** Kalinka's own browser tests (journeys, accessibility scans and visual regression) use Playwright Test with TypeScript, in one folder, `browser-tests/`, run in CI and on the maintainer's machine. Learners never need Node. Supply chain: a lockfile, `npm ci`, pinned versions, install scripts off, Dependabot for npm, and the latest Node LTS release. The Java rule that core tests assert with AssertJ binds Java tests only, not these TypeScript tests.
- **Rejected:** Playwright for Java, which ships the same browser engine a little later and has no test runner with screenshot assertions, HTML report, UI mode and fixtures; Vitest and React Testing Library, since there is no React.
- **Why:** the visual regression needs screenshot assertions, which Playwright Test has and Playwright for Java lacks. One thin browser folder keeps Node away from learners.

## TEST-DECISION-11 Planted defects prove the tests of every risk of 12 or more

- **Decision:** every risk scored 12 or more passes only when its tests catch every defect of a small planted set, chosen and planted by a reviewer who did not build the feature ([planted defects](risk-register.md#planted-defects-for-risks-of-12-or-more)). Mutation testing stays for the Java code it reaches, in addition.
- **Rejected:** mutation testing alone, which reaches only the Java mutation targets; the builder planting defects in their own feature.
- **Why:** a planted defect tests the risk itself, page words and browser behavior included. A builder tends to plant the defects their own tests already catch.

## TEST-DECISION-12 Page logic and words are tested in Java

- **Decision:** the logic of the server-built pages and every word on them are tested in Java, with Spring MVC page tests and AssertJ. The browser tests stay thin.
- **Rejected:** component tests in a browser framework.
- **Why:** the pages are rendered in Java, so a Java test is the lowest level that can see a page's words. It is fast, and it fails at the line that broke.
