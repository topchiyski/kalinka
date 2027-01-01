# Compatibility and installability test specification

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Performance](performance.md) · [Security](security.md) · [Accessibility](accessibility.md) · **Compatibility**

*Version 1.0.0 · last reviewed 2026-12-30 · test basis: [technical design FUNCTIONAL-REQUIREMENT-1, NON-FUNCTIONAL-REQUIREMENT-1, D8, D9](../../design/technical-design.md) · risks: [RISK-04](../risk-register.md#register) (score 16), [RISK-09](../risk-register.md#register), [RISK-19](../risk-register.md#register)*

## Matrix

| Dimension | Values tested | Why these |
|---|---|---|
| Operating system | Ubuntu 24.04, macOS 26, Windows Server 2025 (GitHub-hosted runners; the labels are pinned, see the [pipeline](../../devops/pipeline.md#runners)) | The three platforms learners use |
| JDK | Temurin 25 (latest LTS, per [version policy D9](../../design/technical-design.md)) | The only supported runtime; an older JDK is tested only for its error message (COMPATIBILITY-02) |
| Browser engines | Chromium via Playwright. Planned: Firefox and WebKit | Chromium covers Chrome and Edge; the other two will cover Firefox and Safari |
| IDE | IntelliJ IDEA (free tier) and Visual Studio Code, current releases | Manual, see below |

## Test conditions

| ID | Condition | Expected | Automated in | Gate |
|---|---|---|---|---|
| COMPATIBILITY-01 | Fresh clone on each OS, `./academy` (or `academy.cmd`) | Server ready, one lesson test passes, browser page reachable | `ci` / `setup-matrix` | Main |
| COMPATIBILITY-02 | `./academy` and `academy.cmd` with JDK 21 on the path, and with no JDK at all | Stops within 5 s with a message naming JDK 25 and the IntelliJ download path; no stack trace | `ci` / `setup-matrix` | Main |
| COMPATIBILITY-03 | Repository cloned into a path with spaces and non-ASCII characters; Windows user name with spaces | Everything works; home resolution correct | planned: `nightly` / `extended-compat` | Planned: nightly |
| COMPATIBILITY-04 | Port 8080 already in use | A message that port 8080 is in use, telling the learner to stop the other program; exit code 2; lesson tests still run (in-process Shelf, [TEST-CONDITION-GRADER-10](../test-design/grading-engine.md#bug-delivery)) | planned: `nightly` / `extended-compat` | Planned: nightly |
| COMPATIBILITY-05 | Second start with the network disconnected, after one successful online build | Starts and runs offline | planned: `nightly` / `extended-compat` | Planned: nightly |
| COMPATIBILITY-06 | Journeys JOURNEY-01 to JOURNEY-05 in Chromium, Firefox and WebKit | Pass in all three | planned: Playwright projects | Planned: main |
| COMPATIBILITY-07 | Start from the IDE on each OS: the command the "Start Kalinka" run setting runs | Today answers and the header reads "Kalinka is running"; a real click per IDE per system in the manual checks | planned in the setup matrix | Main |
| COMPATIBILITY-08 | Open in IDE on each OS, with a fake IDE | The fake IDE is asked to open the file at its line; before release, one real click on a Mac and on Linux by a person who did not build it | planned in the setup matrix | Main, release |

## Manual checks

Run before each release on at least one machine per OS, recorded in a [session sheet](../exploratory/session-sheet-template.md):

1. Open the cloned repository in IntelliJ: Maven import completes without manual steps.
2. The committed run configuration appears and starts the academy.
3. The green arrow next to an exercise runs it, and the browser updates.
4. Markdown preview: relative links between lessons and these testing documents are clickable.
5. With JDK 25 missing, IntelliJ's JDK download prompt leads to a working setup.
6. Planned: in IntelliJ IDEA and in Visual Studio Code, one click on the "Start Kalinka" run setting starts Kalinka, the browser opens on Today and lesson 01 opens in the IDE (COMPATIBILITY-07).
7. On Windows, in each IDE, Open in IDE from a result opens the file at its line. Planned: the same click on a Mac and on Linux, made by a person who did not build it (COMPATIBILITY-08).
