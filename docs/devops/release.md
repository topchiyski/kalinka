# Release

> [DevOps hub](README.md) · [Pipeline](pipeline.md) · **Release** · [Governance](governance.md) · [Supply chain](supply-chain.md) · [Decisions](decisions.md)

*Version 1.0.0 · last reviewed 2026-12-30*

## What a release is

Learners use `main` through `git clone` and `git pull`. A release is a **named, verified point on `main`** that the README, a post or a bug report can point at. It is not a different build: the tag points at a commit that already passed the main gate.

| Published | Where | Why |
|---|---|---|
| Git tag `vX.Y.Z` | repository | What learners check out: `git checkout vX.Y.Z` |
| GitHub Release with notes | Releases page | The human-readable change summary |
| `kalinka-vX.Y.Z.tar.gz` | release asset | A source bundle for people who cannot use git (offline workshops, corporate networks) |
| `kalinka-vX.Y.Z-sbom.cdx.json` | release asset | CycloneDX SBOM of every Java and npm dependency |
| `SHA256SUMS` | release asset | Integrity check without GitHub tooling |
| Build provenance attestations | GitHub attestations store, Sigstore transparency log | Proof that GitHub Actions built the assets from this tag ([supply chain](supply-chain.md#provenance)) |

Nothing is published to Maven Central or npm. Nothing here is a library.

The course videos are not part of a release of Kalinka. They are files of releases of their own, under tags such as `clips-2027-01-04`, never marked as the latest release. The [release workflow](../../.github/workflows/release.yml) does not start on such a tag, so these files carry no build provenance attestation; each one is checked against the course's clip list before it is kept. A clips release is made as a draft, gets all its files, and is then published once as an immutable release, so clips that follow get a release of their own.

## Versioning

Semantic versioning, applied to what a learner depends on: their progress, their lesson IDs, and the command they run.

| Bump | When | Examples |
|---|---|---|
| MAJOR | A learner's existing progress or habits break | Event log format change the tolerant reader cannot read; lesson IDs removed without `aliases:`; `./academy` command or required JDK changes |
| MINOR | New learning content or features, nothing breaks | New lesson or course; new browser screen; new planted bugs |
| PATCH | Fixes only | Wrong hint, broken link, grader bug fix, dependency update |

The version lives in the root `pom.xml`. The release workflow refuses a tag that does not match it.

**Pre-releases.** A version that is not for everyone yet also gets a plain `vX.Y.Z`, with the GitHub Release marked as a pre-release, and no suffix such as `-rc.N`. The tag pattern in `release.yml` accepts plain `vX.Y.Z` only, which keeps one code path.

## Cutting a release

1. **Gate check.** On the commit you will tag:
   - the latest `ci` run on `main` is green;
   - the latest `nightly` run is green, or was rerun green on this commit;
   - no open issue labelled `severity:s1` or `severity:s2` ([severity](../testing/defect-management.md#severity));
   - no open `nightly-failure` issue.
2. **Test summary report.** Fill in the [template](../testing/reports/test-summary-report-template.md) with a GO, GO WITH CONDITIONS or NO GO verdict, and commit it under `docs/testing/reports/`.
3. **Release notes.** Write `docs/releases/vX.Y.Z.md` from the [template](../releases/README.md). Name what changed for learners first, then contributors.
4. **Version.** Set `<version>X.Y.Z</version>` in the root `pom.xml`. Merge 2 to 4 through a normal pull request.
5. **Tag.** On the merged commit: `git tag -s vX.Y.Z -m "vX.Y.Z" && git push origin vX.Y.Z`. Only the maintainer can push `v*` tags ([tag ruleset](governance.md#rulesets)).
6. **Approve.** `release.yml` re-runs the integration tests, all content proofs and the fresh-clone self-test on all three OSes, and relies on the green `main` from step 1 for the other gates. It then waits on the `release` environment for the maintainer's approval before publishing.
7. **Verify.** Download the tarball and run `gh attestation verify kalinka-vX.Y.Z.tar.gz -R topchiyski/kalinka`. Then run the fresh-clone check by hand once, on your own machine, from the tag.
8. **Announce.** Only after step 7.

## Rollback

Clones cannot be recalled. Rolling back means **publishing a better version fast and making the bad one obviously bad.**

| Step | Action |
|---|---|
| 1 | Edit the bad GitHub Release: mark it pre-release, prepend "Do not use: see vX.Y.Z+1" to the notes |
| 2 | Revert the offending commit on `main` through a PR (the PR gate still applies; urgency does not skip it) |
| 3 | Cut `vX.Y.(Z+1)` with the steps above |
| 4 | If learner progress could be affected, add an "If you updated to vX.Y.Z" section to the new notes with the exact recovery step |

Never delete or move a published tag. Someone has already checked it out, and a tag that changes meaning breaks the provenance chain. The [tag ruleset](governance.md#rulesets) blocks it anyway.

## Upgrade compatibility

The riskiest thing a release can do is lose a learner's progress. These checks run before every release:

| Risk | Control | Test |
|---|---|---|
| New code cannot read old event logs | Versioned event schema; tolerant reader ignores unknown fields; archived profiles from previous releases are kept as fixtures | CHARTER-08; event-log tests in the [event log spec](../testing/test-design/event-log-and-home.md) |
| A renamed lesson orphans progress | Old IDs listed under `aliases:`; `LessonIdConsistencyTest` fails if an ID disappears from `main` without an alias | TEST-CONDITION-CONTENT-04 |
| A new JDK requirement | MAJOR bump, called out first in the notes; `./academy` prints the exact fix | COMPATIBILITY-01 |

## Release cadence

There is no calendar. Release when a product milestone is met (for example a finished course), or when a patch is needed. A MINOR release per finished lesson batch is a sensible default once course 1 is complete.
