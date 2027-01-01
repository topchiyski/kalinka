# Test design: event log and academy home

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Test design index](README.md)

*Version 1.0.0 · last reviewed 2026-12-19 · test basis: [technical design §6.1 to 6.3, §7](../../design/technical-design.md) · risks: [RISK-03](../risk-register.md#register), [RISK-05](../risk-register.md#register), [RISK-10](../risk-register.md#register), [RISK-13](../risk-register.md#register)*

## Academy home resolution

**Technique:** decision table over the four sources, first match wins. "Set" means present and non-empty.

| ID | System property | Env variable | `academy.local.properties` | Expected home | Automated in |
|---|---|---|---|---|---|
| TEST-CONDITION-HOME-01 | set | not set | absent | system property value | `AcademyHomeResolverTest` |
| TEST-CONDITION-HOME-02 | set | set | present | system property value | `AcademyHomeResolverTest` |
| TEST-CONDITION-HOME-03 | not set | set | present | env value | `AcademyHomeResolverTest` |
| TEST-CONDITION-HOME-04 | not set | not set | present, absolute path | file value | `AcademyHomeResolverTest` |
| TEST-CONDITION-HOME-05 | not set | not set | absent | `~/.kalinka/profiles/default/` | `AcademyHomeResolverTest` |
| TEST-CONDITION-HOME-06 | not set | not set | present, relative path, resolver started in a module subfolder | path resolved against repo root, not the module folder | `AcademyHomeResolverTest` |
| TEST-CONDITION-HOME-07 | not set | not set | present, key missing or empty | default, plus one warning | `AcademyHomeResolverTest` |
| TEST-CONDITION-HOME-08 | not set | not set | no `.mvn` folder anywhere up the tree | default, no exception | `AcademyHomeResolverTest` |
| TEST-CONDITION-HOME-09 | any | any | any | Property: paths with spaces, non-ASCII characters and Windows separators resolve to the same normalized absolute path on every run | `AcademyHomeResolverProperties` |

## Isolation guard

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-ISOLATION-01 | A file matching `*.jsonl` is tracked anywhere outside the fixture folders listed in [test data](../test-data.md#fixtures) | Build fails and names the file | `IsolationGuardTest` |
| TEST-CONDITION-ISOLATION-02 | `academy.local.properties` or anything under `.kalinka/` is tracked | Build fails and names the file | `IsolationGuardTest` |
| TEST-CONDITION-ISOLATION-03 | Fresh clone on each OS, `./academy` started, one lesson test run with no overrides | `GET /api/progress` returned zero before the run; after the run, `git status --porcelain` is empty (nothing written inside the repo) | `ci` / `setup-matrix` |

TEST-CONDITION-ISOLATION-01 also asserts the exemption works only in the fixture folders: a `*.jsonl` placed in `src/main/resources` must fail the build ([TEST-DECISION-08](../decisions.md#test-decision-08-fixtures-are-the-only-tracked-event-logs)).

## Format and tolerant reader

**Techniques:** equivalence partitioning of line classes; property-based for mixed inputs.

| ID | Input class | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-LOG-01 | Valid event of each type (`test.finished`, `lesson.viewed`, `plan.set`, `progress.reset`); `plan.set` with each of its optional fields `days`, `time` and `zone` and with none; `progress.reset` with and without its optional `archive` | Round-trips: every field equal after write and read; validates against `contracts/event-v1.schema.json` | `EventRoundTripTest` |
| TEST-CONDITION-LOG-02 | Corrupt line between valid lines | Corrupt line skipped, one warning naming the line number, all valid lines read | `EventLogReaderTest` |
| TEST-CONDITION-LOG-03 | Incomplete last line (simulated crash mid-write) | Previous lines intact, incomplete line skipped; the next append starts on a new line | `EventLogReaderTest` |
| TEST-CONDITION-LOG-04 | Unknown `type` | Skipped silently (counted in debug log) | `EventLogReaderTest` |
| TEST-CONDITION-LOG-05 | Unknown extra field on a known type | Ignored; known fields read | `EventLogReaderTest` |
| TEST-CONDITION-LOG-06 | `v` higher than supported | Line skipped with a warning that names the version; startup continues | `EventLogReaderTest` |
| TEST-CONDITION-LOG-07 | Missing file, empty file | Empty read model, no file created until the first write | `EventLogReaderTest` |
| TEST-CONDITION-LOG-08 | CRLF line endings, UTF-8 BOM at file start | Parsed identically to LF without BOM | `EventLogReaderTest` |
| TEST-CONDITION-LOG-09 | Any mix of valid and invalid lines | Exactly the valid events, in order, never an exception | `EventLogReaderProperties` |

## Concurrent appends

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-LOG-10 | Two separate JVM processes each append 1,000 events at full speed | 2,000 lines, each valid JSON, all IDs unique, no partial lines | `ConcurrentAppendIT` (runs on all 3 OSes) |
| TEST-CONDITION-LOG-11 | 8 threads in one JVM append 500 events each (JUnit parallel execution) | 4,000 valid lines, no `OverlappingFileLockException` | `ConcurrentAppendIT` |
| TEST-CONDITION-LOG-12 | Lock held by another process longer than the timeout | Append gives up after the retry budget, prints one warning, and the learner's test result is unchanged | `LockTimeoutIT` |

## Redaction

**Techniques:** boundary value analysis on the truncation limit; property-based on paths.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-LOG-13 | `error.message` of 499, 500 and 501 characters | 499 and 500 kept whole; 501 truncated to 500 with a truncation marker | `RedactionTest` |
| TEST-CONDITION-LOG-14 | Message contains `user.home` in Unix form, Windows form, different drive-letter case, and percent-encoded form, and, on Windows, with its last folder in the short form (its first six letters and digits, `~` and a number) | Every occurrence replaced with `~`; another user's short form, a short form with a letter right after its number, and a short form outside the home's folder stay | `RedactionTest` |
| TEST-CONDITION-LOG-15 | Any generated message containing the home path at any position | Output never contains the home path or the OS username | `RedactionProperties` |
