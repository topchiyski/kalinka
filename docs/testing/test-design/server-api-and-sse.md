# Test design: server API and live stream

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · [Test design index](README.md)

*Version 1.0.0 · last reviewed 2026-12-13 · test basis: [technical design §6.4, §7](../../design/technical-design.md) · risks: [RISK-05](../risk-register.md#register), [RISK-07](../risk-register.md#register), [RISK-08](../risk-register.md#register), [RISK-10](../risk-register.md#register)*

Security conditions for the same endpoints (Host, Origin, bind address) are in the [security spec](../non-functional/security.md).

## Ingestion

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-API-01 | Notify after appending 3 lines | Only the 3 new lines are read, from the stored offset | `IngestionIT` |
| TEST-CONDITION-API-02 | Same event delivered by notify and by the poll | Ingested once (deduplicated by event ID) | `IngestionIT` |
| TEST-CONDITION-API-03 | Notify lost (listener cannot reach the server) | Event visible through the poll; boundary: visible by 2.5 s, not required at 1.5 s | `IngestionIT` |
| TEST-CONDITION-API-04 | Server restarted on a log of 1,000 golden events | Rebuilt read model equals the golden expected model | `IngestionIT` |
| TEST-CONDITION-API-05 | Events appended while the server is down | All ingested on the next start, in order | `IngestionIT` |

## Progress API

**Techniques:** equivalence partitioning of learner histories; boundary values on week edges.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-API-06 | Empty profile | Documented zero-state JSON (no nulls, all counters 0); validates against the API schema | `ProgressReadModelTest` |
| TEST-CONDITION-API-07 | Item attempted 3 times: escaped, then caught, then caught | First-attempt catch rate uses only the first attempt; current status is complete | `ProgressReadModelTest` |
| TEST-CONDITION-API-08 | All visible bugs caught, one hidden bug escaped | Item complete; hidden result kept for the hidden catch-rate metric only | `ProgressReadModelTest` |
| TEST-CONDITION-API-09 | Plan "Tuesday and Thursday"; activity at Sunday 23:59 and Monday 00:00 local time | Counted in the correct ISO weeks; uses the learner's time zone, not UTC | `ProgressReadModelTest` |
| TEST-CONDITION-API-10 | Event with an old item ID listed under `aliases:` of a renamed lesson | Credited to the new item | `AliasMappingTest` |
| TEST-CONDITION-API-17 | `POST /api/plan` with valid days, time and zone; with an unknown day, a repeated day, a bad time, an unknown zone or a missing field | Valid: 204, a `plan.set` line, the plan in `GET /api/progress`, `resync` on the stream. Invalid: 400 with a plain message, nothing written | `PlanEndpointTest` |
| TEST-CONDITION-API-22 | Two clones of the repository started in turn on the same academy home | `GET /api/progress` and `GET /api/skill-card` answer the same in both; progress lives in the home, not in the clone | `ReCloneIT` |

## API shape v1

What `GET /api/progress` answers. TEST-CONDITION-API-06 validates it against [progress-v1.schema.json](../../../contracts/progress-v1.schema.json). Version 1 extends v0 additively: every v0 field keeps its name and meaning.

```json
{"items":[{"item":"rest-assured/01-first-request/exercise-1","attempts":3,"lastStatus":"PASSED",
           "lastBugs":[{"id":"lesson-01-v1","verdict":"CAUGHT","hidden":false},{"id":"lesson-01-hidden-bug-1","verdict":"CAUGHT","hidden":true}],
           "lastEventId":"0193f2c1-...","lastTs":"2026-12-01T08:40:12.004Z",
           "complete":true,"firstAttempt":{"caught":0,"total":3}}],
 "counts":{"events":3,"items":1},
 "courses":[{"course":"rest-assured","itemsComplete":1,"itemsTotal":11,"firstAttempt":{"caught":0,"total":3},"hiddenBugs":{"caught":1,"total":1}}],
 "plan":{"days":["TUESDAY","THURSDAY"],"time":"08:30","zone":"Europe/Sofia","thisWeek":{"plannedDays":2,"practiceDays":1},"weeksKept":1},
 "devProfile":"D:\\kalinka-dev"}
```

- Items are sorted by ID; `lastTs` is UTC with milliseconds.
- `counts.events` counts `test.finished` events since the last `progress.reset`.
- `complete`: some attempt caught every visible bug (TEST-CONDITION-API-08). `firstAttempt`: visible bugs caught by the first attempt only (TEST-CONDITION-API-07).
- `courses`: one entry per course in the clone, from the lessons' front-matter. `itemsTotal` counts the course's exercises, the final project included; `hiddenBugs` counts hidden bugs caught, per exercise by its best attempt. Rates are counts, never percentages.
- `plan`: the weekly rhythm (TEST-CONDITION-API-09). A week is the ISO week in the plan's zone, and a practice day is a local date with a `test.finished` or a `lesson.viewed`. `weeksKept` counts weeks kept, never consecutive weeks; no field names a missed week.
- `hint`, `plan` and `devProfile` are left out when absent, so the answer has no nulls; `devProfile` appears only when the resolved home is not the default.
- Zero state: `{"items":[],"counts":{"events":0,"items":0},"courses":[{"course":"rest-assured","itemsComplete":0,"itemsTotal":11,"firstAttempt":{"caught":0,"total":0},"hiddenBugs":{"caught":0,"total":0}}]}`.
- A `progress.reset` or an undo sends `resync` on the stream, and so does a `plan.set`.

## Skill card

What `GET /api/skill-card` answers, for a learner who earned lessons 01, 03 and 08 (08 by its first exercise alone) and caught 6 of the final project's 13 bugs (lessons 04 to 07 left out here):

```json
{"credit":"Kalinka, by Stoyan Topchiyski",
 "lessons":[{"lesson":"rest-assured/01-first-request","title":"The status code that lies","claim":"I can write an API test ...","caught":4,"total":4,"hiddenCaught":true,"earned":true},
            {"lesson":"rest-assured/02-response-bodies","title":"Right shape, wrong data","claim":"I can assert values ...","caught":3,"total":4,"hiddenCaught":false,"earned":false},
            {"lesson":"rest-assured/03-collections-and-pagination","title":"Lists that lose, repeat or miscount","claim":"I can test a paged list ...","caught":4,"total":4,"hiddenCaught":true,"earned":true},
            {"lesson":"rest-assured/08-maintainable-suites-and-final-project","title":"The contract that drifted, and the final project","claim":"I can pin a response's shape ...","caught":4,"total":4,"hiddenCaught":true,"earned":true}],
 "finalProject":{"caught":6,"total":13,"earned":false},
 "total":{"caught":21,"total":46,"lessonsEarned":3},
 "text":"<claim 01> (caught 4 of 4 planted bugs, the hidden ones included)\n<claim 03> (...)\n<claim 08> (...)\nCourse total: caught 21 of 46 planted bugs, 3 lesson claims earned.\nPractice evidence from my own machine.\nKalinka, by Stoyan Topchiyski"}
```

- Only a lesson's own exercises count (type `exercise`, not a final project item); a bad and good example, a red test and a solution never count.
- Each exercise counts its best attempt, never its latest, so rebuilding an exercise for practice never takes a claim away. A claim is earned when one attempt of each exercise caught every bug, the hidden ones included.
- The final project (the Orders items, all hidden) has its own line, "Final project: caught 13 of 13 bugs, all hidden", only when every bug is caught; the course total counts it.
- Unearned lessons and an unearned final project are in the answer with `earned: false` and never in `text`. On a dev profile, `devProfile` is in the answer and the first line of `text` is "DEV PROFILE (development profile): this card was made on a test profile".
- Nothing is signed. The card names no other person, ranks nothing and gives no percentage.

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-API-18 | An exercise attempted with the hidden bug escaped, without its hidden bug, then caught in full, then run again weaker; a bad and good example run | A lesson's claim is earned only when one attempt caught every bug of each of its exercises, the hidden ones included; the best attempt counts, not the latest; the bad and good example never counts | `SkillCardTest` |
| TEST-CONDITION-API-19 | Lesson 08's first exercise caught in full, the final project at 6 of 13, then at 13 of 13 | Lesson 08's claim is earned by its first exercise alone; the final project line appears in the text only at 13 of 13; unearned lessons stay in the answer with `earned: false` and never appear in the text | `SkillCardTest` |
| TEST-CONDITION-API-20 | The card made on a dev profile, and on the default home | Dev profile: the text's first line is "DEV PROFILE (development profile): this card was made on a test profile" and the answer has `devProfile`. Default home: neither | `SkillCardTest` |
| TEST-CONDITION-API-21 | The card text, and every message of the reset, undo and plan endpoints | None says certified, verified, certificate, ISTQB or exam; none holds a phrase of the lint lists for pressure and for the person | `SkillCardTextTest`, `ProgressMessagesTextTest` |

## Reset state transitions

```mermaid
stateDiagram-v2
  [*] --> Empty
  Empty --> Active: first event
  Active --> Active: more events
  Active --> Empty: reset (log archived)
  Empty --> Active: restore archive
```

`POST /api/progress/reset` answers `200 {"archive":"<file name>"}`. `POST /api/progress/undo-reset` (no body) answers `200 {"restored":"<file name>"}` while the log holds only the reset line, `409 {"message"}` otherwise, and `503 {"message"}` when another program holds the log; a refused undo changes nothing.

| ID | Transition or condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-API-11 | Active → reset | Old log moved to `archive/events-<timestamp>.jsonl`; new log contains only `progress.reset`; progress is zero | `ResetFlowIT` |
| TEST-CONDITION-API-12 | Two resets within one second | Two distinct archives; no file overwritten | `ResetFlowIT` |
| TEST-CONDITION-API-13 | Reset while a listener is appending | Every event ends up in exactly one file (old archive or new log); none lost | `ResetFlowIT` |
| TEST-CONDITION-API-14 | Reset → undo, with no event after the reset | The archive moves back to `events.jsonl` byte for byte; progress equals the progress before the reset; the reset's log is kept as a new archive | `ResetFlowIT` |
| TEST-CONDITION-API-15 | Reset → new event → undo | 409 with a plain message that names the archive file; no file and no progress changes | `ResetFlowIT` |
| TEST-CONDITION-API-16 | Reset → undo → undo | The second undo gets 409 "There is no reset to undo"; no file changes | `ResetFlowIT` |

## Live stream

| ID | Condition | Expected | Automated in |
|---|---|---|---|
| TEST-CONDITION-SSE-01 | Subscriber connected, event ingested | `test.finished` and updated progress delivered; latency measured by [PERFORMANCE-01](../non-functional/performance.md#test-conditions) | `EventStreamIT` |
| TEST-CONDITION-SSE-02 | Client reconnects with `Last-Event-ID` | Missed events replayed, no duplicates | `EventStreamIT` |
| TEST-CONDITION-SSE-03 | Two browser tabs subscribed | Both receive every event | `EventStreamIT` |
| TEST-CONDITION-SSE-04 | Connection idle for 5 minutes | Heartbeat comments keep it open | `EventStreamIT` |
| TEST-CONDITION-SSE-05 | Server shuts down | Stream closes cleanly; the page shows the stopped banner ([TEST-CONDITION-FRONTEND-05](frontend.md#page-test-conditions), [TEST-CONDITION-FRONTEND-12](frontend.md#page-test-conditions)) | `EventStreamIT` |
