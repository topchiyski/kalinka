# Exploratory test charters

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · **Charters** · [Session sheet template](session-sheet-template.md)

*Version 1.0.0 · last reviewed 2026-12-13 · method: session-based test management, 60 to 90 minute time-boxed sessions*

Scripts check what we predicted. These charters look for what we didn't. Each session produces a [session sheet](session-sheet-template.md) filed in `docs/testing/reports/sessions/`, and every defect found gets a regression test before it is closed ([defect management](../defect-management.md#regression-rule)).

Charter format: *Explore* target, *with* resources, *to discover* information.

## CHARTER-01 First hour as a new learner

- **Explore** the path from "I found this repo on LinkedIn" to the first green exercise graded against bugs
- **with** a clean machine or a fresh OS user, no prior setup, only the README
- **to discover** every point of hesitation, every error message that doesn't say what to do, and the time to first green
- **Risks:** [RISK-04](../risk-register.md#register) · **When:** on each OS once per release · **Timebox:** 60 min

## CHARTER-02 Cheat the grader

- **Explore** ways to make exercises report "all caught" without real testing: tests that always fail under any header, assertions on timing, catching all exceptions, reading the bug selector, assumptions, reflection on the Shelf
- **with** the course 1 exercises and the [grading rules](../test-design/grading-engine.md#grading-rules)
- **to discover** any path where the grader credits a test that would not catch the bug in real work
- **Risks:** [RISK-01](../risk-register.md#register), [RISK-14](../risk-register.md#register) · **When:** after any change to the grading engine · **Timebox:** 90 min

## CHARTER-03 Abuse the progress file

- **Explore** the event log under hostile conditions: hand-edits, deletion while the server runs, a read-only file, a full disk, two servers at once, killing the server mid-ingest
- **with** a dev profile (`academy.local.properties`) and a script that generates noise
- **to discover** any state where progress is lost, double-counted, or startup fails
- **Risks:** [RISK-05](../risk-register.md#register), [RISK-10](../risk-register.md#register) · **When:** before a release that changes the event log · **Timebox:** 60 min

## CHARTER-04 Hostile environment

- **Explore** setup and daily use on Windows with antivirus active, a path with spaces, a non-ASCII user name, a slow disk, a corporate proxy
- **with** a Windows VM
- **to discover** environment-specific failures the CI runners don't reproduce
- **Risks:** [RISK-04](../risk-register.md#register), [RISK-05](../risk-register.md#register) · **When:** before a release that changes the setup · **Timebox:** 60 min

## CHARTER-05 Lesson clarity walk

- **Explore** one lesson end to end as its intended learner
- **with** the lesson only, no solution
- **to discover** where the theory is wrong or unclear, where a hint gives away the answer, and where the escaped-bug hint fails to teach
- **Risks:** [RISK-02](../risk-register.md#register) · **When:** every new or changed lesson (part of the [definition of done](../quality-gates.md#definition-of-done)) · **Timebox:** 45 min

## CHARTER-06 Assistive technology walk

- **Explore** journeys JOURNEY-01 and JOURNEY-03 using only a keyboard, then with NVDA on Windows and VoiceOver on macOS
- **with** the [accessibility spec](../non-functional/accessibility.md)
- **to discover** barriers that automated scans miss: announcement order, focus traps, unclear labels
- **Risks:** [RISK-11](../risk-register.md#register) · **When:** every release that changes a screen · **Timebox:** 60 min

## CHARTER-07 Dark-pattern audit

- **Explore** every screen, message and notification the product shows
- **with** the banned-mechanics list (loss-framed streaks with paid freezes, guilt notifications, hearts or lives, rewards for volume, variable random rewards, fake social proof) and Thaler's three tests (transparent, easy to opt out, serves the learner's own goal)
- **to discover** any wording or mechanic that pressures, guilts or misleads, including subtle ones a string lint can't find
- **Risks:** [RISK-12](../risk-register.md#register) · **When:** before a release with a new engagement feature · **Timebox:** 45 min

## CHARTER-08 Upgrade with old progress

- **Explore** pulling a newer version of the repository on top of a profile with weeks of progress, including renamed lessons and a newer event schema
- **with** an archived profile from an older release
- **to discover** orphaned progress, wrong completion figures, or startup warnings that alarm learners
- **Risks:** [RISK-08](../risk-register.md#register), [RISK-10](../risk-register.md#register) · **When:** every release after launch · **Timebox:** 45 min

## CHARTER-09 Make Open in IDE open something else

- **Explore** the Open in IDE request with a crafted page, paths, links, names and two requests at once
- **with** Kalinka running and the [security spec](../non-functional/security.md#test-conditions)
- **to discover** any way the server opens a file outside the course, runs another program or acts for another page
- **Risks:** [RISK-17](../risk-register.md#register) · **When:** before release, and after any change to Open in IDE · **Timebox:** 60 min

## CHARTER-10 The version 1 screens walk

- **Explore** each screen in its own session: Today, Lessons, a lesson page, Results, Guides, Skill card, Help, About, settings and the Shelf page
- **with** the screen's [state transitions](../test-design/frontend.md#state-transitions) and the banned-mechanics list of CHARTER-07
- **to discover** a state the page shows wrongly, a word that pressures or misleads, and any mechanic on the banned list
- **Risks:** [RISK-11](../risk-register.md#register), [RISK-12](../risk-register.md#register), [RISK-18](../risk-register.md#register), [RISK-19](../risk-register.md#register) · **When:** before release · **Timebox:** 45 min per screen
