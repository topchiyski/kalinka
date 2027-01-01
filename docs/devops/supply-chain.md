# Supply chain security

> [DevOps hub](README.md) · [Pipeline](pipeline.md) · [Release](release.md) · [Governance](governance.md) · **Supply chain** · [Decisions](decisions.md)

*Version 1.0.0 · last reviewed 2026-12-30 · product-side threats (localhost guard, DESIGN-CHANGE-01) live in the [security test spec](../testing/non-functional/security.md)*

Learners run this repository's code on their own machines, often their work laptops. A compromised dependency or workflow here does not hit our server; it hits theirs. That makes supply chain the main security surface of the project.

## Threat model

| ID | Threat | Path | Control | Residual |
|---|---|---|---|---|
| SUPPLY-CHAIN-01 | Malicious pull request runs code with repository write access | A workflow triggered by `pull_request_target` or `workflow_run` checks out fork code | Neither trigger is used. PR workflows run with the fork's read-only token and no secrets. First-time contributors need approval to run workflows | Low |
| SUPPLY-CHAIN-02 | A third-party action is compromised (tag moved to malicious code) | `uses: owner/action@v1` resolves to a new commit | Every action pinned to a full commit SHA; allow-list of non-GitHub actions; Dependabot proposes updates as reviewable PRs | Low |
| SUPPLY-CHAIN-03 | A compromised dependency release reaches learners | New Maven or npm version with malicious code | 7-day Dependabot cooldown, so most malicious releases are pulled first; dependency review on every PR; lockfiles; `npm ci --ignore-scripts`. Planned: a nightly CVE scan | Medium: a patient attacker can wait 7 days |
| SUPPLY-CHAIN-04 | The Maven wrapper downloads a tampered Maven | Mirror or network attack on first run | `distributionSha256Sum` and `wrapperSha256Sum` in `maven-wrapper.properties`; the wrapper refuses a mismatch | Low |
| SUPPLY-CHAIN-05 | Token leak from a workflow | Secret printed in logs or used by a compromised step | No workflow uses a repository secret today; one is planned (`NVD_API_KEY`, read-only scope, for the nightly scan); `persist-credentials: false` on every checkout; `permissions: contents: read` by default, widened per job | Low |
| SUPPLY-CHAIN-06 | Tampered release asset | Asset replaced after publishing, or built off-CI | Assets built only in `release.yml`; attestations bound to the workflow and commit; `SHA256SUMS`; tag ruleset blocks moving tags | Low |
| SUPPLY-CHAIN-07 | Secret committed by a contributor | `.env` or token in a PR | Secret scanning with push protection; isolation guard rejects learner data files | Low |
| SUPPLY-CHAIN-08 | Tool downloaded in CI is tampered | `curl` of a binary | Checksums verified before execution (`actionlint` in `ci.yml`) | Low |

## Controls

### Pinning

| What | How | Updated by |
|---|---|---|
| GitHub Actions | Full 40-character commit SHA plus a `# vX.Y.Z` comment | Dependabot `github-actions`, grouped weekly |
| Runner images | Explicit OS labels (`ubuntu-24.04`, `windows-2025`, `macos-26`) | Manual, when GitHub retires a label ([runners](pipeline.md#runners)) |
| JDK | `temurin` 25 via `setup-java`, matching the technical design's latest-LTS policy (D8, D9) | Manual at each Java LTS |
| Maven | Wrapper properties with SHA-256 checksums | Manual: `./mvnw wrapper:wrapper` then refresh checksums |
| Node (CI and the maintainer's browser tests; learners never run Node) | `browser-tests/.nvmrc`, the latest LTS line | Manual |
| Maven dependencies | Versions in the pom (Spring Boot BOM for most) | Dependabot `maven`; version updates are [paused until later in January](#dependency-updates) |
| npm dependencies | `browser-tests/package-lock.json`, exact versions, installed with `npm ci --ignore-scripts` | Dependabot `npm` |
| CLI tools in CI | Version plus SHA-256 check | Manual |

### Permissions

Each workflow starts with `permissions: contents: read` (Scorecard uses `read-all`). Jobs widen only what they need:

| Job | Extra permissions | Why |
|---|---|---|
| `ci` / `publish-reports` | `pages: write`, `id-token: write` | Pages deployment |
| `nightly` / `report-failure` | `issues: write` | Open the failure issue |
| `codeql` / `analyze` | `security-events: write` | Upload results |
| `scorecard` / `analysis` | `security-events: write`, `id-token: write` | Upload and publish the score |
| `release` / `publish` | `contents: write`, `id-token: write`, `attestations: write` | Create the release and sign attestations |

### Secrets

| Secret | Scope | Used by | Rotation |
|---|---|---|---|
| `NVD_API_KEY` (planned) | Repository secret | No workflow yet; the planned nightly CVE scan only | Yearly, or at once if exposed (revoke first, then update the repository secret) |

There are no deployment credentials, because there is no deployment target. `GITHUB_TOKEN` is the only credential in use today and is scoped per job.

## Dependency updates

Dependabot ([`dependabot.yml`](../../.github/dependabot.yml)) opens grouped weekly PRs for actions and npm for `browser-tests/`. Maven version updates are paused until later in January (`open-pull-requests-limit: 0`), because REST Assured 7 and the waiting group of smaller updates need changes in this repository first. That limit does not count security updates, GitHub's options reference says, so a fix for a known vulnerability in a Maven dependency still gets its PR. The `cooldown: default-days: 7` setting only keeps releases younger than a week out; it does not apply the technical design's version policy D9 ("latest GA after its first patch") by itself. D9 means a new minor line is taken only once its first patch is out: a Dependabot PR that proposes an `x.y.0` release waits (or is closed) until `x.y.1` exists. GitHub's options reference says the cooldown applies to version updates only, not security updates, so a fix for a known vulnerability is not delayed by it. A Dependabot PR is merged like any other: through the PR gate, and with the main gate checked afterwards. Major-version bumps are not grouped, so each gets its own PR and its own changelog read.

## SBOM

The `sbom` Maven profile is still empty. Once it is filled in, before the first release, it produces a CycloneDX aggregate SBOM (`target/bom.json`) covering Java dependencies, htmx among them, since it comes from Maven. The release job attaches that file and stops while it is missing. What learners get is built without npm: the packages in `browser-tests/` only run tests. When a page built ahead of time with npm is added, a second SBOM from its lockfile is attached too.

## Provenance

`release.yml` signs build provenance for every asset with `actions/attest`. For public repositories, GitHub's documentation says these attestations use the Sigstore public-good instance and are written to a public transparency log. Anyone can check that an asset came from this repository's workflow at a given commit:

```sh
gh attestation verify kalinka-vX.Y.Z.tar.gz -R topchiyski/kalinka
```

## Scorecard

[`scorecard.yml`](../../.github/workflows/scorecard.yml) publishes an OpenSSF Scorecard. Target: 8.0 or higher once the rulesets are on. `UNVERIFIED`: the exact score this configuration reaches. Some checks, such as Fuzzing and CII Best Practices, need work outside this document. The badge goes in the README only after the first run, so the README never advertises a number nobody has measured.

## Sources

- [GitHub Docs: Using artifact attestations to establish provenance for builds](https://docs.github.com/actions/security-guides/using-artifact-attestations-to-establish-provenance-for-builds)
- [actions/attest-build-provenance README (points new implementations to actions/attest)](https://github.com/actions/attest-build-provenance)
