# Glossary

> [Testing hub](README.md) · [Strategy](test-strategy.md) · [Risks](risk-register.md) · [Traceability](traceability-matrix.md) · [Quality gates](quality-gates.md) · [Architecture](test-architecture.md)

*Version 1.0.0 · last reviewed 2026-12-13*

General testing terms follow the ISTQB Glossary. Project terms are defined here once and used with exactly this meaning everywhere else. The words a learner reads, with the old terms they replace, are on the [word list](../../contracts/word-list.md).

## Testing terms (ISTQB meaning)

| Term | Meaning in this project |
|---|---|
| Error | A human mistake, by a developer, author or tester |
| Defect | The flaw an error leaves in code, content or documentation |
| Failure | Observed behavior that differs from the expected result |
| Test basis | The documents a test is derived from: the technical design, grading rules, lesson contract checks, course documents |
| Test condition | A testable aspect of a test item, with a stable ID such as `TEST-CONDITION-GRADER-02` |
| Test oracle | The source that tells us the expected result (see [test strategy, section 7](test-strategy.md#7-the-test-oracle-problem)) |
| Regression test | A test that guards against a fixed defect coming back |
| Mutation score | Share of injected code changes (mutants) that the test suite detects |
| Exit criteria | Conditions that must hold to end a test activity or release ([release gate](quality-gates.md#release-gate-exit-criteria)) |
| Charter | The mission of one exploratory testing session ([charters](exploratory/charters.md)) |

## Project terms

| Term | Meaning |
|---|---|
| Academy home | The folder holding one learner's progress, outside the repository ([technical design §6.1](../design/technical-design.md)) |
| Dev profile | An academy home selected by `academy.local.properties`, used by the author for manual testing |
| System under test (the Shelf) | The system under test bundled with the product, which learners write tests against |
| Planted bug | A deliberate, documented change to the Shelf's behavior that a good test should detect |
| Planted defect | A defect a reviewer who did not build the feature puts into Kalinka's own code on purpose, to prove the tests of one risk catch it; removed after the run. Not a planted bug, which is in the Shelf for learners ([planted defects](risk-register.md#planted-defects-for-risks-of-12-or-more)) |
| Caught | The learner's test failed with an assertion error under a planted bug ([GRADER-RULE-2](test-design/grading-engine.md#grading-rules)) |
| Escaped | The learner's test passed under a planted bug: the bug went undetected |
| Errored | The learner's test crashed, timed out or was skipped under a planted bug: not counted as caught |
| Hidden bug | A planted bug that is graded but never hinted at, used to measure whether skills transfer |
| Reference solution | The hidden test proving every planted bug of an exercise can be caught |
| Bad example | The bad half of a lesson's bad and good example (`@BadExample`), proven to miss at least one planted bug |
| First green | A learner's first exercise that passes on the bug-free Shelf with every visible planted bug caught |
