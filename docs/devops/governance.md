# Repository governance

> [DevOps hub](README.md) · [Pipeline](pipeline.md) · [Release](release.md) · **Governance** · [Supply chain](supply-chain.md) · [Decisions](decisions.md)

*Version 1.0.0 · last reviewed 2026-11-16*

GitHub's settings are this project's only infrastructure. They cannot live in the repository as code without a third-party tool, which would itself need an admin token (see [DEVOPS-DECISION-01](decisions.md#devops-decision-01-no-deployment-environment)). So they are recorded here as a checklist, re-checked at every release.

**Owner of this page:** the maintainer. **Check:** tick every row before each release; a row that cannot be ticked is a release blocker.

## Branching model

Trunk-based. `main` is always releasable. Work happens on short-lived branches (under a few days), merged by **squash** so each PR is one commit on `main` and reverts are one command. No `develop`, no release branches ([DEVOPS-DECISION-03](decisions.md#devops-decision-03-trunk-based-development-with-squash-merges)).

## Rulesets

**Settings → Rules → Rulesets.** Use rulesets, not classic branch protection.

### Ruleset `main`

Target: default branch. Enforcement: active. Bypass list: empty, including admins. A rule the maintainer can bypass is a suggestion.

| Rule | Setting |
|---|---|
| Restrict deletions | on |
| Block force pushes | on |
| Require linear history | on |
| Require a pull request before merging | on; required approvals **0 while solo, 1 once a second maintainer exists**; dismiss stale approvals on push; require review from code owners: off (turn it on with the first required approval); require conversation resolution |
| Allowed merge methods | squash only |
| Require status checks to pass | on; require branches to be up to date; checks listed in [pipeline: required status checks](pipeline.md#required-status-checks) |
| Require code scanning results | CodeQL, alerts of severity high or above block (`UNVERIFIED`: confirm the rule name in the ruleset editor) |

### Ruleset `release-tags`

Target: tags matching `v*`. Bypass list: the maintainer only (to create tags).

| Rule | Setting |
|---|---|
| Restrict creations | on (only bypass actors create release tags) |
| Restrict updates | on (a published tag never moves) |
| Restrict deletions | on |
| Block force pushes | on |

## Code owners

[`.github/CODEOWNERS`](../../.github/CODEOWNERS) routes every PR to the maintainer, and calls out the paths where a careless change does the most damage:

- `academy-junit/` and the planted-bug catalog: they decide every learner's verdict ([RISK-01](../testing/risk-register.md#register)).
- `.github/`, `.mvn/`, `mvnw`: they execute code in CI and on learner machines.

The maintainer is `@topchiyski`. If ownership moves to an organization, update this file in the same PR as the transfer; GitHub ignores CODEOWNERS lines with unknown users.

## Actions settings

**Settings → Actions → General.**

| Setting | Value | Why |
|---|---|---|
| Actions permissions | Allow the owner's, GitHub's, and selected non-GitHub actions: `lycheeverse/lychee-action@*`, `ossf/scorecard-action@*` | Every third-party action is a dependency with write access to the run |
| Require actions to be pinned to a full-length commit SHA | on, if offered (`UNVERIFIED`: availability for personal accounts) | Enforces [DEVOPS-DECISION-05](decisions.md#devops-decision-05-pin-everything-update-with-a-cooldown) server-side |
| Fork pull request workflows from outside collaborators | Require approval for first-time contributors | A first PR can contain a workflow change |
| Workflow permissions | Read repository contents and packages permissions | Default token is read-only; jobs widen explicitly |
| Allow GitHub Actions to create and approve pull requests | off | No automation can approve its own change |

## Environments

**Settings → Environments.**

| Environment | Deployment branches and tags | Protection |
|---|---|---|
| `github-pages` | `main` only | none beyond the branch rule |
| `release` | tags `v*` only | required reviewer: the maintainer; prevent self-review off (solo maintainer) |

The `release` environment is the second key: a pushed tag alone cannot publish a release.

## Security settings

**Settings → Code security** (free for public repositories).

| Feature | Value |
|---|---|
| Private vulnerability reporting | on (used by [SECURITY.md](../../SECURITY.md)) |
| Dependency graph | on |
| Dependabot alerts | on |
| Dependabot security updates | on |
| Secret scanning | on |
| Push protection | on |
| Code scanning | advanced setup, via [`codeql.yml`](../../.github/workflows/codeql.yml) (not default setup, which would duplicate it) |

## Repository hygiene

| Item | Value |
|---|---|
| Default branch | `main` |
| Automatically delete head branches | on |
| Issues | on, with the [bug template](../../.github/ISSUE_TEMPLATE/bug_report.yml) |
| Labels | four exist today: `area:grading`, `area:content`, `type:bug`, `status:triage` (used by the issue forms), next to GitHub's default labels. The other [defect management labels](../testing/defect-management.md#labels) are created when first needed |
| Wikis, Projects | off (the repository is the documentation) |
| Discussions | on at public launch, for learner questions that are not bugs |
| Social preview | set: it is the image LinkedIn shows |
