# DevOps decisions

> [DevOps hub](README.md) · [Pipeline](pipeline.md) · [Release](release.md) · [Governance](governance.md) · [Supply chain](supply-chain.md) · **Decisions**

*Version 1.0.0 · last reviewed 2026-12-30 · numbering continues the technical design's D-series and the testing TEST-DECISION series, with prefix DEVOPS-DECISION*

## DEVOPS-DECISION-01 No deployment environment

**Decision:** No cloud, containers, Kubernetes or infrastructure-as-code. "Deploy" means merge to `main` plus a tagged release.
**Why:** The product runs on learners' machines. Every hosted component would need uptime, cost and a privacy policy, and none is needed.
**Rejected:** A demo instance in the cloud, which adds a server to secure and contradicts "we don't phone home". A Docker image for learners, which adds an install the product rules out (learners need only git and a JDK).
**Revisit when:** a hosted component becomes necessary (opt-in telemetry collection, a skill-card verification service). That component gets its own design, its own IaC and its own environments.

## DEVOPS-DECISION-02 GitHub-hosted standard runners only

**Decision:** No self-hosted runners and no larger runners.
**Why:** GitHub's documentation says standard GitHub-hosted runners are free for public repositories, while larger runners are billed even there. A self-hosted runner on a public repository would run fork PR code on a machine you own.
**Revisit when:** the repository goes private, which makes the macOS minute multiplier the dominant cost.

## DEVOPS-DECISION-03 Trunk-based development with squash merges

**Decision:** One long-lived branch (`main`), short PRs, squash merges, linear history.
**Why:** Fewer moving parts for a solo maintainer. Each change is one revertable commit, and lead time stays short.
**Rejected:** Git-flow with `develop` and release branches: ceremony that buys nothing when releases are cut from `main`.

## DEVOPS-DECISION-04 Built UI committed and checked in CI

**Status:** not in use today. The server builds Kalinka's own pages from templates (D27 in the [technical design](../design/technical-design.md)), so there is no bundle to check, and the `frontend` job is gone. The decision applies again when a page built ahead of time with npm is added.

**Decision:** The production build of `frontend/` is committed to `academy-server/src/main/resources/static`. The `frontend` job rebuilds it and fails if the committed files differ.
**Why:** Learners clone the repository and must never need Node (technical design NON-FUNCTIONAL-REQUIREMENT-1). The freshness check stops the classic failure where a source change ships with a stale bundle.
**Rejected:** A bot that commits the bundle after merge (needs a writable token and lets automation change `main`); building in the release workflow only (learners on `main` between releases would get a stale UI).
**Revisit when:** the bundle grows so large that diffs become unreadable, or the build turns out not to be deterministic across machines.

## DEVOPS-DECISION-05 Pin everything, update with a cooldown

**Decision:** Actions by full SHA, runners by OS version, tools by checksum. Dependabot proposes updates weekly with a 7-day cooldown.
**Why:** Moving tags and `-latest` labels change the build without a commit. The cooldown keeps brand-new releases out; the technical design's version policy D9 (a new minor line only after its first patch) is applied when reviewing each Dependabot PR.
**Cost accepted:** about one grouped update PR per ecosystem per week to review.

## DEVOPS-DECISION-06 No privileged triggers, no secrets in PR workflows

**Decision:** `pull_request_target` and `workflow_run` are not used. PR workflows have no secrets. No workflow uses a repository secret today; the one that is planned, for the nightly dependency scan, stays out of PR workflows.
**Why:** These triggers are the standard way public repositories get compromised through pull requests (SUPPLY-CHAIN-01).
**Revisit when:** a contributor workflow genuinely needs to comment on PRs. Then use a separate, minimal workflow that never checks out PR code.

## DEVOPS-DECISION-07 Releases are attested source bundles with hand-written notes

**Decision:** SemVer tags; GitHub Releases with a tarball, SBOM, checksums and provenance attestations; notes written by a person in `docs/releases/`.
**Why:** Learners use git, so the release is mostly a named, verified point. Hand-written notes suit a learning product better than generated commit lists, which read as noise to learners.
**Rejected:** release-please or semantic-release: they add a bot with write access, and they need conventional commits from every contributor.

## DEVOPS-DECISION-08 No automatic retries in CI

**Decision:** No `retry` actions and no rerun-on-failure. This applies the testing decision [TEST-DECISION-04](../testing/decisions.md#test-decision-04-no-automatic-retries) to the pipeline.
**Why:** A retry hides exactly the class of failure (timing, platform) that learners will hit.

## DEVOPS-DECISION-09 Test reports published from main only

**Decision:** Pages shows the reports of the latest `main` run. PR reports stay as run artifacts.
**Why:** Visitors see real, current evidence, and a PR cannot publish to the site.

## DEVOPS-DECISION-10 Main gate runs after merge

**Decision:** The 3-OS matrix, mutation and end-to-end jobs run on push to `main`, not on every PR.
**Why:** It keeps the PR gate under 10 minutes and inside the macOS concurrency limit.
**Cost accepted:** platform-specific breaks are found after merge, and nothing else merges until `main` is green again. A red main blocks releases.
**Revisit when:** more than 2 main-red incidents a month trace to platform differences. Then run `setup-matrix` on PRs that touch `academy-core`, `academy-server`, the scripts or the wrapper, or adopt a merge queue (`UNVERIFIED`: merge queue availability for repositories owned by a personal account).

## DEVOPS-DECISION-11 Public-only jobs skip on private copies

**Decision:** Code scanning, Scorecard, dependency review and the reports site run only when the repository is public. Each one reads the repository visibility and skips itself otherwise; a missing value counts as private. In a private repository, reports are uploaded only from a failed job and kept 3 days.
**Why:** On GitHub Free these features need a public repository, and artifact storage for private repositories is a small allowance shared by the whole account. A private copy still runs every other job, including the main gate on all three systems, and stays green when the code is green.
**Cost accepted:** a private copy has no code scanning, Scorecard result, dependency review or reports site, and no reports of green runs.
**Revisit when:** not needed when a repository becomes public: the same workflow files then run all four jobs and keep reports as before.
