# How Kalinka is built, checked and released

> **DevOps hub** · [Pipeline](pipeline.md) · [Release](release.md) · [Governance](governance.md) · [Supply chain](supply-chain.md) · [Decisions](decisions.md) · [Testing hub](../testing/README.md)

*Version 1.0.0 · last reviewed 2026-11-16*

## There is no server to deploy to

Kalinka runs on each learner's machine: `git clone`, then `./academy`. Nothing is hosted, so the usual DevOps vocabulary maps differently:

| Usual meaning | Here |
|---|---|
| Deploy to production | Merge to `main` (learners who `git pull` get it) and tag a release |
| Production environment | Thousands of learner laptops on Windows, macOS and Linux that we never see |
| Rollback | Revert on `main` and publish a patch release; clones cannot be recalled |
| Infrastructure as code | None. GitHub settings are the only infrastructure, and [governance](governance.md) records them as a checklist |
| Monitoring | CI health, the nightly gate, issue reports, and opt-in telemetry later |
| Hosted artifacts | GitHub Releases (source bundle, SBOM, checksums, provenance) and GitHub Pages (test reports) |

The design consequence: **the CI matrix is the production environment we can observe.** Every claim about "works on a learner's machine" is proven by a clean-machine job on all three operating systems ([DEVOPS-DECISION-01](decisions.md#devops-decision-01-no-deployment-environment)).

## What lives where

```mermaid
flowchart LR
  subgraph GH["GitHub (the only infrastructure)"]
    PR["Pull request"] -->|ci.yml PR gate| M["main"]
    M -->|ci.yml main gate| P["Pages: test reports"]
    N["nightly.yml"] --> M
    M -->|tag vX.Y.Z| R["release.yml"]
    R --> REL["GitHub Release<br/>source bundle, SBOM,<br/>SHA256SUMS, attestations"]
    S["codeql.yml, scorecard.yml,<br/>Dependabot"] --> SEC["Security tab"]
  end
  M -->|git clone / pull| L["Learner machines"]
  REL -->|optional download| L
```

## Documents

| Document | Answers |
|---|---|
| [Pipeline](pipeline.md) | Which workflows run when, what each job proves, the build contract the workflows assume, cost and limits |
| [Release](release.md) | Versioning, how a release is cut, what is published, rollback, upgrade compatibility for learner progress |
| [Governance](governance.md) | Branch and tag rulesets, required checks, code owners, repository security settings, as a click-by-click checklist |
| [Supply chain](supply-chain.md) | Threat model for the repository and CI, pinning, permissions, secrets, SBOM, provenance, Scorecard |
| [Decisions](decisions.md) | DEVOPS-DECISION-01 to DEVOPS-DECISION-10, each with the rejected alternative and the signal to revisit it |

## Files this set defines

| Path | Purpose |
|---|---|
| [`.github/workflows/ci.yml`](../../.github/workflows/ci.yml) | PR gate and main gate |
| [`.github/workflows/nightly.yml`](../../.github/workflows/nightly.yml) | Nightly gate; opens an issue on failure |
| [`.github/workflows/codeql.yml`](../../.github/workflows/codeql.yml) | Static analysis for Java and TypeScript |
| [`.github/workflows/scorecard.yml`](../../.github/workflows/scorecard.yml) | OpenSSF Scorecard |
| [`.github/workflows/release.yml`](../../.github/workflows/release.yml) | Tag-triggered release with attestations |
| [`.github/dependabot.yml`](../../.github/dependabot.yml) | Weekly updates for npm and actions, with a 7-day cooldown; Maven version updates are [paused until later in January](supply-chain.md#dependency-updates) |
| [`.github/CODEOWNERS`](../../.github/CODEOWNERS) | Review routing for grading and supply-chain paths |
| [`SECURITY.md`](../../SECURITY.md) | Vulnerability reporting and release verification |
| [`scripts/build-report-site.sh`](../../scripts/build-report-site.sh) | Index page for the Pages report site |
| [`docs/releases/`](../releases/README.md) | Hand-written release notes, one file per tag |

## How this relates to testing

The [quality gates](../testing/quality-gates.md) say *what* must pass. These documents say *how GitHub runs it*. When the two disagree, the quality gates win and this set is fixed. The mapping, job by job, is in [pipeline: gate mapping](pipeline.md#gate-mapping).
