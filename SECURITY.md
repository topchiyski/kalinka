# Security policy

Kalinka runs on your own machine and serves `localhost:8080`. It has no hosted service and stores no learner data outside your computer.

## Supported versions

There is no release yet, so `main` is supported: pull it to get fixes. From the first release on, only the latest release receives fixes.

## Reporting a vulnerability

Use **GitHub private vulnerability reporting**: the "Report a vulnerability" button on this repository's Security tab. Please do not open a public issue for security problems.

Include the version or commit, your operating system, steps to reproduce and the impact you see. You will get an acknowledgement within 7 days and a fix plan or a reasoned "not a vulnerability" within 30 days.

## What counts

In scope: the local server (`academy-server`), the grading engine, the build scripts, the GitHub Actions workflows, and release assets. Especially:

- A web page you visit being able to read or change your local progress (see `docs/testing/non-functional/security.md`, finding DESIGN-CHANGE-01)
- Code execution from lesson content or from the event log
- Workflow changes that could leak tokens or publish unreviewed releases

Out of scope: the deliberately buggy behavior of the Shelf API under `/shelf` when a planted bug is selected. Those bugs are the curriculum.

## Verifying a release

Every file of a Kalinka release, one whose tag looks like `v1.2.3`, carries a build provenance attestation:

```sh
gh attestation verify kalinka-vX.Y.Z.tar.gz -R topchiyski/kalinka
```
