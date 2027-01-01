# Release notes

> [DevOps hub](../devops/README.md) · [Release process](../devops/release.md)

One file per tag, named `vX.Y.Z.md`. The [release workflow](../../.github/workflows/release.yml) publishes the file as the GitHub Release text and fails if it is missing.

## Unreleased

- The project front door: a full README with mission and status, a contributing guide, a code of conduct, a NOTICE file, a docs index, a roadmap, and issue forms for wrong grades and lesson feedback.

## Template

Copy this into `docs/releases/vX.Y.Z.md`:

```markdown
# Kalinka vX.Y.Z

## For learners
- What you can do now that you could not before (new lessons, fixes to hints or graders)
- Anything you must do after `git pull` (usually nothing)

## Breaking changes
- None. (For a MAJOR release: what breaks, and the exact step to recover.)

## For contributors
- Changes to the lesson contract, build, or platform requirements

## Quality evidence
- Test summary report: docs/testing/reports/<file>.md (verdict: GO)
- Verify the assets: gh attestation verify kalinka-vX.Y.Z.tar.gz -R topchiyski/kalinka
```
