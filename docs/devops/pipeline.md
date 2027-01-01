# Pipeline

> [DevOps hub](README.md) · **Pipeline** · [Release](release.md) · [Governance](governance.md) · [Supply chain](supply-chain.md) · [Decisions](decisions.md)

*Version 1.0.0 · last reviewed 2026-12-30*

## Workflows

| Workflow | Trigger | Purpose | Blocks |
|---|---|---|---|
| [`ci.yml`](../../.github/workflows/ci.yml) | every pull request; push to `main` | PR gate on both; main gate jobs only on push | Merging (PR gate jobs are required checks) and releasing (main must be green) |
| [`nightly.yml`](../../.github/workflows/nightly.yml) | daily 02:17 UTC; manual | Every lesson's planted-bug proofs, the slow checks. Planned: a dependency vulnerability scan, extended compatibility | Releasing; opens a `nightly-failure` issue |
| [`codeql.yml`](../../.github/workflows/codeql.yml) | pull request; push to `main`; weekly | Static analysis, results in the Security tab | Merging when a ruleset requires code scanning results (see [governance](governance.md#rulesets)) |
| [`scorecard.yml`](../../.github/workflows/scorecard.yml) | push to `main`; weekly | OpenSSF Scorecard, public score | Nothing; a visible signal |
| [`release.yml`](../../.github/workflows/release.yml) | tag `vX.Y.Z` | Re-runs integration and all content proofs on 3 OSes plus the fresh-clone self-test, relies on a green `main` for the other gates, publishes attested assets | The release itself |
| Dependabot | weekly (Monday) | Opens update pull requests for npm and actions; Maven version updates are [paused until later in January](supply-chain.md#dependency-updates) | Nothing. An update arrives with the maintainer's next change; these pull requests are closed, never merged |

```mermaid
flowchart TD
  subgraph PRG["PR gate (required checks, target under 10 min)"]
    LW["lint-workflows"]
    D["docs"]
    B["build"]
    DR["dependency-review"]
  end
  subgraph MG["Main gate (push to main)"]
    SM["setup-matrix x3 OS<br/>integration + fresh clone"]
    MU["mutation"]
    E2E["e2e x3 OS<br/>browser tests"]
    PUB["publish-reports to Pages"]
  end
  B --> SM
  B --> MU
  B --> E2E
  SM --> PUB
  MU --> PUB
  E2E --> PUB
```

## Gate mapping

Every check in the [quality gates](../testing/quality-gates.md) that exists runs in the job its row names. A check that is not built yet says planned in both documents.

| Quality gate check | Workflow / job | Test IDs |
|---|---|---|
| Compile (broken Javadoc stops it), unit, component, contract, architecture rules | `ci` / `build` | [test design specs](../testing/test-design/README.md) |
| Isolation guard | `ci` / `build` | TEST-CONDITION-ISOLATION-01, TEST-CONDITION-ISOLATION-02 |
| Security unit tests (localhost guard, path containment) | `ci` / `build` | SECURITY-02 to SECURITY-07 |
| Sanitized rendering of lesson text | planned: `ci` / `build` | SECURITY-08 |
| Content checks on every lesson | `ci` / `build` | TEST-CONDITION-CONTENT-01 to TEST-CONDITION-CONTENT-10 |
| Page tests: the logic and the words of the pages | `ci` / `build` | the [page test conditions](../testing/test-design/frontend.md#page-test-conditions) that name a Java test |
| Documentation gate: links and anchors | `ci` / `docs` | TEST-CONDITION-CONTENT-11 |
| Documentation gate: traceability, version lines | `ci` / `build` (`DocsConsistencyTest`) | traceability rules 1 to 4 |
| Integration tests on 3 OSes, fresh clone | `ci` / `setup-matrix` | COMPATIBILITY-01, COMPATIBILITY-02, TEST-CONDITION-ISOLATION-03, SECURITY-01 |
| Mutation gate | `ci` / `mutation` | thresholds in [quality gates](../testing/quality-gates.md#mutation-gate) |
| Browser tests of today's pages | `ci` / `e2e` | the IDs in their titles ([browser tests](../../browser-tests/README.md#what-the-tests-prove)) |
| End-to-end journeys, accessibility scan, visual regression | planned: `ci` / `e2e` | JOURNEY-01 to JOURNEY-03, ACCESSIBILITY-01 |
| Latency PERFORMANCE-01 | planned: `ci` / `e2e` (`LatencyHarness` used by `j01-first-green.spec.ts`) | PERFORMANCE-01 |
| Cold start PERFORMANCE-02 | planned: a timed step in `ci` / `setup-matrix` | PERFORMANCE-02 |
| All lessons' planted-bug proofs | `nightly` / `content-proofs` | TEST-CONDITION-CONTENT-05 to TEST-CONDITION-CONTENT-09 |
| Dependency vulnerability scan | planned: no job runs it yet | SECURITY-09 |
| Rebuild time, log footprint, listener overhead | `nightly` / `extended-compat` | PERFORMANCE-03 to PERFORMANCE-05 |
| Extended compatibility | planned: `nightly` / `extended-compat` | COMPATIBILITY-03 to COMPATIBILITY-05 |
| Static analysis | `codeql` / `analyze` | none of its own |
| Release gate | `release` / `gates` + the [release checklist](release.md#cutting-a-release) | exit criteria 1 to 7 |

Jobs that exist only for the pipeline itself: `lint-workflows` (actionlint with shellcheck), `dependency-review` (new vulnerable or copyleft-licensed dependencies in a PR), `publish-reports`.

## Required status checks

Set in the `main` ruleset ([governance](governance.md#rulesets)):

`lint-workflows`, `docs`, `build`, `dependency-review`, `analyze (java-kotlin)`, `analyze (javascript-typescript)`

The main gate is **not** required on pull requests. Running the macOS and Windows matrix on every PR would push the PR gate past its 10-minute target. The cost: a platform-specific break is found after merge. Nothing else merges until `main` is green again, and a red main blocks releases until fixed ([DEVOPS-DECISION-10](decisions.md#devops-decision-10-main-gate-runs-after-merge)).

## Build contract

The workflows assume these exist. They are part of the walking skeleton, and each one becomes a TODO in the first PR that adds `ci.yml`. No condition in a workflow asks whether a file exists, so a step that needs a missing file fails instead of being skipped; `WorkflowConditionsTest` checks that. Maven only warns about a profile that does not exist, so `WorkflowProfilesTest` checks that every profile a workflow names is there.

| Item | Contract | Used by |
|---|---|---|
| `mvnw`, `.mvn/wrapper/maven-wrapper.properties` | Maven 3.10.x; `distributionSha256Sum` and `wrapperSha256Sum` set ([supply chain](supply-chain.md#controls)) | all Java jobs |
| Maven profile `integration` | Failsafe `*IT` tests, without the slow ones tagged `extended` | `setup-matrix`, `release` |
| Maven profile `mutation` | PIT on the gated packages with thresholds | `mutation` |
| Maven profile `content` | Every lesson's content checks and `*ProofIT` planted-bug proofs, run by Surefire; Failsafe leaves them out when `integration` is also on | `build`, `nightly`, `release` |
| Maven profile `extended` | The slow `*IT` tests, tagged `extended`: PERFORMANCE-03 to PERFORMANCE-05 among them. Asked for alone: with `integration` on too, none of them runs | `extended-compat` |
| Maven profile `sbom` | CycloneDX aggregate SBOM at `target/bom.json` | `release` |
| `./academy --self-test` | Starts the server against `ACADEMY_HOME`, runs one lesson test, asserts zero prior progress and one new event, stops, exits non-zero on any failure. Until course tests are enabled, the lesson test is the worked example `rest-assured/01-first-request/example-1` (the grading engine and the course tests arrive later); from then on it is the reference solution of `rest-assured/01-first-request/exercise-1` | `setup-matrix`, `release` |
| `browser-tests/.nvmrc`, `browser-tests/package-lock.json` | Node's LTS line and the lockfile | `e2e` |
| npm script `test` in `browser-tests/` | Starts the server from its jar on a free port with a new home, then runs the browser tests in Chromium | `e2e` |
| `docs/releases/vX.Y.Z.md` | Release notes for the tag | `release` |

## Runners

| Runner label | Why this one |
|---|---|
| `ubuntu-24.04` | PR gate and most main-gate jobs |
| `windows-2025` | Learners on Windows: paths, line endings, `academy.cmd`, file locking. Its Maven steps run `mvnw.cmd` in the `cmd` shell, as the launcher does on Windows |
| `macos-26` | Learners on Apple Silicon |

Labels are pinned instead of `-latest`, because `-latest` labels move to a new OS version without notice and would change the "production" environment underneath a passing build. When GitHub announces a label's retirement, add the new label next to the old one in the matrices, and remove the old one once both are green.

## Cost and limits

- **Minutes.** GitHub says Actions usage is free for standard GitHub-hosted runners in public repositories. Larger runners are billed even then; this pipeline uses none. If the repository is ever private, macOS minutes count at 10× and Windows at 2× the included quota, and the macOS matrix becomes the cost driver.
- **Concurrency.** The Free plan allows 20 concurrent jobs, of which at most 5 run on macOS. A push to `main` runs at most 7 `ci` jobs at once; nightly uses 4.
- **Caching.** `setup-java` caches `~/.m2`, and `setup-node` caches npm, both keyed on lockfiles. No other caches: a cache that silently changes outcomes is worse than a slower build.
- **Artifacts.** Reports are kept 14 days for PRs and 30 days for main. The Pages site keeps the latest main run only.
- **Private copies.** Four jobs use features that GitHub Free offers only to public repositories: code scanning (`analyze`), Scorecard (`analysis`), `dependency-review` and the reports site (`publish-reports`). In a private copy of the repository they skip themselves and report success, and run unchanged once the repository is public, so there is nothing to switch back ([DEVOPS-DECISION-11](decisions.md#devops-decision-11-public-only-jobs-skip-on-private-copies)). Every other job still runs, including the main gate on Linux, Windows and macOS. Artifact storage in a private repository is a small, account-wide allowance, so a private copy uploads reports only from a failed job and keeps them 3 days.

## Pipeline service levels

| Measure | Target | How measured |
|---|---|---|
| PR gate duration, p90 | under 10 min | Actions run durations of `ci` on `pull_request` |
| Main red time | under 1 working day per incident | time from first red `ci` on `main` to the next green |
| Nightly pass rate | 95 % of nights over 30 days | `nightly` run history |
| Flaky quarantine count | 0 | [metrics](../testing/metrics-and-reporting.md) |

## DORA, adapted

| Key | Definition here | Instrument |
|---|---|---|
| Deployment frequency | Merges to `main` per week, and releases per month | git log; Releases page |
| Lead time for changes | First commit on a branch to merge on `main` | PR timestamps |
| Change failure rate | Releases followed by a patch release within 7 days for a regression | Releases page, `escaped` label |
| Failed deployment recovery time | Bad release published to fixed release published | Release timestamps on the Releases page |

All four are `NOT_MEASURED` until the first release. The test summary report of each release records them ([report template](../testing/reports/test-summary-report-template.md)).
