# Session sheet template

> [Testing hub](../README.md) · [Charters](charters.md) · [Defect management](../defect-management.md)

*Version 1.0.0 · last reviewed 2026-11-19*

Copy this file to `docs/testing/reports/sessions/YYYY-MM-DD-CHARTER-<number>-tester-N.md`, where N is the tester's number, and fill it in during the session, not afterwards.

```markdown
# Session: CHARTER-<number> <charter title>

- Tester number:
- Date and start time:
- Duration (planned / actual):
- Build: commit SHA
- Environment: OS, JDK, IntelliJ version, browser

## Charter
<copy the charter's explore / with / to discover lines>

## Time split (percent)
- Setup:
- Testing:
- Investigating and reporting defects:

## Notes
<what you did, what you saw, in time order; short lines are fine>

## Defects found
| Issue | Title | Severity |
|---|---|---|

## Questions and issues (not defects)
<unclear behavior, missing information, things to discuss>

## Follow-up
- New test conditions to add (spec and ID):
- Charter to repeat or split:
```

Severity definitions: [defect management](../defect-management.md#severity).
