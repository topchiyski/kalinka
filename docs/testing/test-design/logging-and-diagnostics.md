# Test design: logging and diagnostics

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Test design index](README.md)

*Version 1.0.0 · last reviewed 2026-12-17 · test basis: [technical design 6.2](../../design/technical-design.md#62-files-in-the-academy-home) and NON-FUNCTIONAL-REQUIREMENT-8 · risks: [RISK-13](../risk-register.md#register)*

When something goes wrong on a learner's computer, the first question is what happened. The server answers it with one log file, `kalinka.log` in the academy home's `logs` folder, and the file must never hold what names the learner. These conditions check both halves: each boundary writes its line, and every line is masked before it reaches the file. A command then gathers the log and its neighbors into one bundle the learner can look at and send.

## Lines at the boundaries

Each boundary writes one line at a fixed level. A line names what happened, never a request body, a query string or a path with the user's home in it.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-DIAGNOSTICS-01 | The server starts and stops | One start line at information level with the version, the academy home with the user's home as `~`, the port and the profile (default or development); one stop line. Spring Boot's own start line, which names the user and the working folder, is off. A warning of the academy home lookup reaches the console once, with the user's home as `~`, never as the path | `ServerLifecycleLogTest`, `ServerModeConsoleTest` |
| TEST-CONDITION-DIAGNOSTICS-02 | A request passes the localhost guard | One line with the method, the path, the status and the milliseconds: at debug level below 500, at information level for a server error | `RequestLogFilterTest` |
| TEST-CONDITION-DIAGNOSTICS-03 | A request carries a query string | The line holds the path only; no part of the query string | `RequestLogFilterTest` |
| TEST-CONDITION-DIAGNOSTICS-04 | The server reads new lines of the event log | One line per batch at debug level with the offsets and the line count; a skipped line is one warning with its number and the reason, and no home path | `ServerLogTest` |
| TEST-CONDITION-DIAGNOSTICS-05 | A graded run finishes in the learner's test run | One line at debug level under the logger of the grading extension, `academy.junit.grading.PlantedBugExtension`, with the item and its caught, escaped and errored counts and the milliseconds | `GradingOutputTest` |
| TEST-CONDITION-DIAGNOSTICS-06 | The server takes in a graded result | One line at information level with the event id, the item, the status and the number of bugs. When it reads the whole log, at its start or again later, one line with the counts stands for all the old events | `ServerLogTest` |
| TEST-CONDITION-DIAGNOSTICS-07 | Open in IDE reads a course file | One line at information level under the IDE configuration's logger with the result, the reason, the IDE and the file inside the course | `IdeFileAccessLogTest` |
| TEST-CONDITION-DIAGNOSTICS-08 | The launcher shows a line | The line also lands in `target/academy-launcher.log` of the clone, with its UTC time and its level: information for a step, warning for a failed one | `DiagnoseLauncherIT` |
| TEST-CONDITION-DIAGNOSTICS-09 | A reset is refused | One warning with the reason and no home path; the refusal is logged once | `ServerLogTest` |
| TEST-CONDITION-DIAGNOSTICS-14 | A graded run prints its result | The learner's console shows the same block, word for word, as before the log file existed, and nothing on the error stream | `GradingOutputTest` |

## The log file

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-DIAGNOSTICS-10 | A line and an exception carry the user's home path, the user name and a secret value | In `kalinka.log` the home path is `~`, the user name and the secret value are `[masked]`, and the event id is kept; a whole file is redacted with no length limit | `ServerLogTest`, `RedactionTest` |
| TEST-CONDITION-DIAGNOSTICS-11 | The running server's file setup | `kalinka.log` in the log folder, rolled at 5 MB into `kalinka.1.log` to `kalinka.4.log`: five files at most | `ServerLogTest` |
| TEST-CONDITION-DIAGNOSTICS-12 | The log folder property is not set | The file goes to `kalinka-logs` under the temporary folder, never into the working folder | `LogFolderDefaultTest` |
| TEST-CONDITION-DIAGNOSTICS-13 | A library module of Kalinka logs a warning inside the running server | The line reaches `kalinka.log` | `ServerLogTest` |
| TEST-CONDITION-DIAGNOSTICS-25 | The masker reads a line | It masks the home path (also with each backslash written twice, as a JSON line writes a Windows path), the user name (also in its Windows short form, as a temporary folder path writes it) and the machine name as whole words, the value of a pair named like a password, token, secret or key (also when it is the value of another pair), and a long run of letters and digits (also with a slash, a plus or a closing equals sign, as base64 writes them); it keeps an event id, a plain word, a long file path whose parts are names (letters, digits only at the end) and a name shorter than two characters; in a bundle file the event id survives too; a line of a megabyte with no space in it is masked in one pass, within seconds | `MaskerTest`, `BundleMaskingTest` |

## The diagnostic bundle

`./academy diagnose` (`academy.cmd diagnose` on Windows) builds a zip the person can open, look at and send with a bug report: the setup bundle by default, the grade dispute bundle with `--grade`. It reads only its allowed folders, masks every file, writes one zip in the academy home's `diagnostics` folder and sends nothing. The security conditions of the bundle are [SECURITY-22 to SECURITY-29](../non-functional/security.md#test-conditions).

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-DIAGNOSTICS-15 | The diagnose mode runs as the launcher runs it | The console shows the command's own lines and no log line; nothing on the error stream; the command's log line goes to `kalinka.log` in the academy home | `DiagnoseModeTest` |
| TEST-CONDITION-DIAGNOSTICS-16 | A setup bundle | It holds `kalinka.log` and its rolled files, the newest 200 lines of the event log, the newest failing run apart, the four launcher files (each over 1 MB by its last 1 MB, marked as cut) and the environment report, and never an exercise file; the command lists the files and the zip and says it sent nothing | `DiagnoseCommandTest` |
| TEST-CONDITION-DIAGNOSTICS-17 | A grade dispute bundle | It adds the newest verdict of each item, hidden bugs marked and no hint, and the course's exercise files after a yes; a line the event reader refuses is never taken as the newest verdict | `DiagnoseCommandTest` |
| TEST-CONDITION-DIAGNOSTICS-18 | Any argument but none or `--grade` | One usage line, exit 1, nothing written | `DiagnoseCommandTest` |
| TEST-CONDITION-DIAGNOSTICS-19 | A grade dispute run | The notice prints first, before the question and before the zip is written: what is inside (the launcher's four files included), that it goes only to the feedback address, that it is used for this one grade and then deleted within 90 days, that the code is never published or reused without written permission, and where the privacy note is; a setup run prints no notice | `DiagnoseCommandTest` |
| TEST-CONDITION-DIAGNOSTICS-23 | The launcher's diagnose mode on a clone whose server build fails | Two lines: where the build output is, with the user's home as `~`, and the guide's section for a failed build; no zip; exit 1 | `DiagnoseLauncherIT` |
| TEST-CONDITION-DIAGNOSTICS-24 | A file is read for the bundle | It is read from the real path that was checked; a folder swapped for a link after the check makes the command stop, and the other file is never read; a long file gives only its last part | `RealPathReadTest` |
| TEST-CONDITION-DIAGNOSTICS-26 | The command reads `academy.repository` | For every set value it starts where the course folder lookup starts; where that lookup falls back to the working folder, the command finds no clone | `RepositoryPropertyTest` |

## The guide, the privacy note and the issue forms

The [guide to the bundle](../../diagnostic-bundle.md) and the [privacy note](../../privacy.md) tell the person what the command promises. These conditions check that they say it in the command's own words.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-DIAGNOSTICS-20 | The guide to the bundle | It quotes the grade dispute notice word for word, tells the person to open the zip and read the files before sending it, says a setup bundle never holds exercise files, and has a section for a failed build | `DiagnosticDocsTest` |
| TEST-CONDITION-DIAGNOSTICS-21 | The privacy note | It says what is collected (the launcher's four files included), why, how long it is kept (deleted, 90 days at the most), who to contact (the feedback address) and how to ask for deletion, and that code sent for a dispute is read for that dispute only and never published or reused without separate written permission | `DiagnosticDocsTest` |
| TEST-CONDITION-DIAGNOSTICS-22 | The issue forms | The bug report form asks for a setup bundle made by `./academy diagnose`, after the person has opened it and looked inside; the wrong grade form says a grade dispute bundle never goes there and names the feedback address to send it to | `DiagnosticDocsTest` |

## Exceptions

Kalinka's own trouble gets a type of its own, so a log line and a bug report tell it apart from a bug in the learner's test.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-DIAGNOSTICS-27 | Kalinka throws an exception on purpose | It is unchecked and has `AcademyException` as its base, the grading engine's trouble with the Shelf included; it keeps its message word for word and its cause, and a blank message is refused, because the message says what was expected, what was found and what to do next | `AcademyExceptionTest`, `ShelfTroubleTest` |
