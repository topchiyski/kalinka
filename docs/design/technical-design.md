# Kalinka: Technical Design v1 (backend, build, progress persistence)

**Version:** 1.0.0, 30 Dec 2026
**Scope:** build tool, module layout, IDE-to-browser event flow, learner progress persistence, isolation of author data from learners.
**Out of scope here:** lesson content, frontend visual design (separate docs later).

---

## 1. Need

A learner clones the repo, runs one command, and works through exercises graded against bugs in IntelliJ while a localhost browser page shows live results. Progress must survive restarts so the engagement mechanics (endowed progress, weekly rhythm, hidden bug-catch rate, skill cards) have real data. Every fresh clone must start with zero progress, even though the author runs the same code daily for manual testing.

## 2. Assumptions and Open Questions

- `ASSUMPTION:` Single learner per machine profile; no accounts, no server-side storage. Multi-user is out of scope.
- `ASSUMPTION:` Event volume is tiny. A heavy learner produces at most a few thousand test runs per course (roughly 0.5 KB each), so a full course stays in low single-digit MB.
- `ASSUMPTION:` Learners have git and a JDK 25 installed, or accept IntelliJ's one-click JDK download. Neither Maven nor Gradle removes this: both wrappers start on a locally installed JVM (Gradle can only auto-download the daemon and toolchain JVMs, not the launcher JVM). See Decision Log D1.
- Decided: Java 25 LTS is the baseline (D8). Spring Boot 4.x supports it.
- Decided: multiple clones on one machine share one progress profile (D3).

**Versions (checked 16 Nov 2026):**
- Spring Boot: 4.1.x is the current stable line; 4.1.0 shipped 10 June 2026, and the reference docs show 4.1.2 as the latest patch. 4.2.0 GA is expected this month (release candidates started the week of 19 Oct). Plan: build on the latest 4.1.x patch, move to 4.2.x once it is GA and the first patch is out. Confirm the exact patch on start.spring.io on the day.
- Maven Wrapper: 3.3.4 is the current stable release.
- Maven itself: `.mvn/wrapper/maven-wrapper.properties` pins 3.10.2. Maven 4.0.0 is still a release candidate (rc-6), so it is not exposed to learners.

## 3. Requirements

| ID | Functional requirement | Priority |
|---|---|---|
| FUNCTIONAL-REQUIREMENT-1 | Start everything with one command (`./academy` / `academy.cmd`) and with one click in IntelliJ (committed run configuration) | Must |
| FUNCTIONAL-REQUIREMENT-2 | Record every run of a lesson test (IDE or Maven) with item ID, result, duration and per-planted-bug outcome | Must |
| FUNCTIONAL-REQUIREMENT-3 | Progress persists across IDE restarts, server restarts and reboots | Must |
| FUNCTIONAL-REQUIREMENT-4 | A fresh clone starts with zero progress, always | Must |
| FUNCTIONAL-REQUIREMENT-5 | The author's manual testing writes to a separate dev profile that never mixes with real learner data, his own included | Must |
| FUNCTIONAL-REQUIREMENT-6 | Learner can reset progress; the old data is archived, not destroyed | Should |
| FUNCTIONAL-REQUIREMENT-7 | Browser receives each new result live | Must |
| FUNCTIONAL-REQUIREMENT-8 | Derived progress view: per-item status, first-attempt catch rate, course completion, weekly-plan adherence | Should |
| FUNCTIONAL-REQUIREMENT-9 | Progress survives `git pull` of new course versions | Should |
| FUNCTIONAL-REQUIREMENT-10 | Export of events for future opt-in telemetry | Could |
| FUNCTIONAL-REQUIREMENT-11 | ENGINE-REQUIREMENT-1: `@Lesson` is meta-annotated with `@ExtendWith(AcademyExtension.class)`. The extension resolves a `RequestSpecification` parameter preconfigured with base URI, base path `/shelf`, JSON content type, the `X-Academy-Bug` header for the current run, and (by default) an admin bearer token. | Must |
| FUNCTIONAL-REQUIREMENT-12 | ENGINE-REQUIREMENT-2: A parameter annotated `@Anonymous` receives the same spec without the token. | Must |
| FUNCTIONAL-REQUIREMENT-13 | ENGINE-REQUIREMENT-3: During every run the extension also sets the static `RestAssured.requestSpecification` (and restores it after). | Must |
| FUNCTIONAL-REQUIREMENT-14 | ENGINE-REQUIREMENT-4: `@GradedAgainstBugs` is a marker that combines with `@Test` or `@ParameterizedTest`. For a parameterized exercise, every invocation must pass on the bug-free Shelf (GRADER-RULE-1), and a bug counts as caught when at least one invocation fails it by assertion (GRADER-RULE-2). | Must |
| FUNCTIONAL-REQUIREMENT-15 | ENGINE-REQUIREMENT-5: Before every invocation (the run on the bug-free Shelf, each bug run, and each row of a parameterized test), the extension calls `POST /shelf/reset`. | Must |
| FUNCTIONAL-REQUIREMENT-16 | ENGINE-REQUIREMENT-6: `@BadExample` marks the bad half of a bad and good example. Content proofs expect it to miss at least one bug ([TEST-CONDITION-CONTENT-06](../testing/test-design/content-and-lessons.md#planted-bug-proofs)); the IDE shows its escapes with the label "this is the bad example". | Must |
| FUNCTIONAL-REQUIREMENT-17 | ENGINE-REQUIREMENT-7: `@GradedAgainstBugs(of = "rest-assured/01-first-request/exercise-1")` lets a solution test borrow the bug set of the exercise it solves. The `src/solutions/java` source set compiles and runs only in the `solutions` and `content` Maven profiles. | Must |
| FUNCTIONAL-REQUIREMENT-18 | ENGINE-REQUIREMENT-8: `BugCatalogConsistencyTest` fails when bug IDs differ between the [catalog](../../courses/api-rest-assured/authoring/planted-bug-catalog.md) and the Shelf bug registry, or when the counts in a lesson's front-matter differ from the catalog. | Must |
| FUNCTIONAL-REQUIREMENT-19 | ENGINE-REQUIREMENT-9: The course module depends on `rest-assured`, `json-schema-validator` (same version through `rest-assured-bom`) and a Jackson version that REST Assured's object mapper supports. | Must |
| FUNCTIONAL-REQUIREMENT-20 | ENGINE-REQUIREMENT-10: The Shelf returns absolute `Location` headers. | Must |
| FUNCTIONAL-REQUIREMENT-21 | ENGINE-REQUIREMENT-11: Order and book IDs restart after `POST /shelf/reset` (books at 26, orders at 1). | Must |
| FUNCTIONAL-REQUIREMENT-22 | ENGINE-REQUIREMENT-12: The Shelf writes every money field with exactly two decimals (`24.50`, `0.00`), as the [Shelf contract](../../courses/api-rest-assured/shelf/shelf-api.md#base-address) says. | Must |
| FUNCTIONAL-REQUIREMENT-23 | DESIGN-CHANGE-01: The server rejects, on every path, any request whose `Host` header is not `localhost` or `127.0.0.1` with the configured port and any request with a foreign `Origin`; on every path except `/shelf/**`, it also rejects any state-changing request without a matching `Origin` and the custom header `X-Academy-Client`. | Must |
| FUNCTIONAL-REQUIREMENT-41 | ENGINE-REQUIREMENT-13: The item ID format accepts three more types: `real-incident`, `prediction`, `red-test`. | Must |
| FUNCTIONAL-REQUIREMENT-42 | ENGINE-REQUIREMENT-14: `@GradedAgainstBugs(of = "<exercise id>")` is allowed on a red-test item in the learner's source set. Its runs are recorded under the item's own ID and never change the status of the exercise it borrows from. | Must |
| FUNCTIONAL-REQUIREMENT-43 | ENGINE-REQUIREMENT-15: When the run on the bug-free Shelf fails, the learner sees the original failure, message and stack trace, next to the "pass against the bug-free Shelf first" line. | Must |
| FUNCTIONAL-REQUIREMENT-44 | ENGINE-REQUIREMENT-16: An item whose bugs are all hidden is valid. Its result shows counts only. | Must |
| FUNCTIONAL-REQUIREMENT-45 | ENGINE-REQUIREMENT-17: The engine shows a hidden bug by its ID only. No run output, event or screen carries its description, category or hint. | Must |
| FUNCTIONAL-REQUIREMENT-46 | ENGINE-REQUIREMENT-18: For each caught bug the learner can read the assertion message the test produced: the IDE shows one result per exercise; the message is shown in the printed block and in the event as `failure`, truncated and masked like `error.message`. A hidden bug shows no message, in the printed block or in the event. | Should |
| FUNCTIONAL-REQUIREMENT-47 | The screen contract: a page shows only the fields of its screen model, built in Java; every word comes from the product; numbers are counts; every state is a value of the model (6.7) | Must |
| FUNCTIONAL-REQUIREMENT-48 | Run states: each planted bug is caught, escaped or errored; a run that was not graded and an errored run each have their own state; none of them counts as caught; a hidden bug shows by its ID only (6.7) | Must |
| FUNCTIONAL-REQUIREMENT-49 | The claim rule: the best run counts for a claim; when the latest graded run of an exercise catches fewer, the drop shows beside the claim and never takes it away (6.7) | Must |
| FUNCTIONAL-REQUIREMENT-50 | Server states and the first start: running, reconnecting and stopped, with both server texts in every page; one click on the "Start Kalinka" run setting starts the server, opens Today and asks the IDE to open lesson 01 (6.7, 6.8) | Must |
| FUNCTIONAL-REQUIREMENT-51 | The setup check reports the system name, the Java version, the IDE found, the port, the start command, the lesson videos and the diagnose command, each worked or failed with its fix, with no absolute path and no home path (6.8) | Must |
| FUNCTIONAL-REQUIREMENT-52 | The lesson videos are release files with a checksum list in the repository: downloaded in the background once the learner says yes, from GitHub only, each kept only after its checksum matches, offline after (6.8) | Must |
| FUNCTIONAL-REQUIREMENT-53 | The giving links are read at run time from `.github/FUNDING.yml`: a platform key by its fixed pattern held in Kalinka, a custom link only when it is https and its host is on the allow list; any other line is skipped and named in the setup check (6.8) | Must |
| FUNCTIONAL-REQUIREMENT-54 | Open in IDE saves the learner's IDE choice and remembers the first success, both as events; nothing about them is kept in the browser (6.8) | Should |

FUNCTIONAL-REQUIREMENT-11 to FUNCTIONAL-REQUIREMENT-22 are the course rest-assured requirements on the platform, ENGINE-REQUIREMENT-1 to ENGINE-REQUIREMENT-12. FUNCTIONAL-REQUIREMENT-23 is DESIGN-CHANGE-01 of the [risk register](../testing/risk-register.md#design-change-requests-raised-by-risk-analysis). Both were accepted into this design. FUNCTIONAL-REQUIREMENT-41, FUNCTIONAL-REQUIREMENT-42, FUNCTIONAL-REQUIREMENT-43, FUNCTIONAL-REQUIREMENT-44, FUNCTIONAL-REQUIREMENT-45 and FUNCTIONAL-REQUIREMENT-46 are ENGINE-REQUIREMENT-13 to ENGINE-REQUIREMENT-18 of the same course, accepted in the same way. FUNCTIONAL-REQUIREMENT-47 to FUNCTIONAL-REQUIREMENT-54 are the screen contract and the server jobs of the version 1 screens ([6.7](#67-the-screen-contract), [6.8](#68-jobs-the-server-does-for-the-pages)).

| ID | Attribute | Target |
|---|---|---|
| NON-FUNCTIONAL-REQUIREMENT-1 | Install friction | Nothing beyond git + JDK 25; no database server, no Node for learners |
| NON-FUNCTIONAL-REQUIREMENT-2 | Feedback latency | IDE run finished to browser updated: p95 under 1 s on a laptop |
| NON-FUNCTIONAL-REQUIREMENT-3 | Durability | 0 events lost when the server is not running; at most the last partial line lost on a crash |
| NON-FUNCTIONAL-REQUIREMENT-4 | Robustness | A corrupted line is skipped with a warning; startup never fails because of data |
| NON-FUNCTIONAL-REQUIREMENT-5 | Isolation | 0 tracked data files in git, enforced by CI on every commit |
| NON-FUNCTIONAL-REQUIREMENT-6 | Footprint | Under 10 MB of progress data per learner per course |
| NON-FUNCTIONAL-REQUIREMENT-7 | Cold start | `NEEDS_INPUT` after first dependency download; proposed target under 20 s |
| NON-FUNCTIONAL-REQUIREMENT-8 | Diagnosability | One local log file, `logs/kalinka.log` in the academy home, with a line at each boundary; every line masked (home path, user name, machine name, secret values); at most 5 files of 5 MB; one command, `./academy diagnose`, builds a masked bundle in `diagnostics/` for the person to look at and send; Kalinka sends nothing |

## 4. Options Considered (persistence)

| Option | Fit | Cost | Delivery speed | Operational burden | Main risk |
|---|---|---|---|---|---|
| **A. Append-only JSON Lines event log + in-memory read model** | All functional requirements; the event log is exactly what behavioral metrics need | Zero dependencies (Jackson ships with Spring Boot) | Fastest | Human-readable, grep-able, nothing to migrate | Concurrent writers from two JVMs; solved with file locks (section 7) |
| B. Embedded H2 file database | All functional requirements, SQL queries | One jar | Fast | Binary file; H2 major versions have changed the on-disk format before, so upgrades need export and import (`UNVERIFIED` for the next major) | Learner progress stranded by a library upgrade |
| C. SQLite via JDBC driver | All functional requirements, SQL queries | One jar with bundled native libraries | Fast | Binary file, schema migrations | Native library edge cases on unusual platforms |
| D. CSV | Simple rows only | Zero | Fast at first | Escaping breaks on failure messages with commas and newlines; nested bug results don't fit rows; schema changes break old files | Silent data corruption |

**Choice: A.** CSV fails on Kalinka's own data: an assertion message with a comma or a newline breaks a row, and per-bug results are nested data. A database adds a schema and a migration story to solve a query problem the project does not have at a few thousand rows. JSON Lines gives an append-only event log: each line is one complete fact, a crash can only damage the last line, and any QA learner can open the file and verify what the tool recorded about them. That transparency suits an audience of testers. The trade-off accepted: there are no ad-hoc SQL queries. If analytics outgrow in-memory processing, project the log into SQLite or DuckDB later without touching the source of truth.

## 5. Architecture

```mermaid
flowchart LR
  subgraph IDE["IntelliJ / Maven test JVM"]
    T["Lesson test<br/>@Lesson(&quot;rest-assured/03-collections-and-pagination/exercise-2&quot;)"]
    X["PlantedBugExtension<br/>(correct run + N bug runs)"]
    L["AcademyListener<br/>(TestExecutionListener)"]
    T --> X --> L
  end
  subgraph HOME["Academy home (outside the repo)"]
    E[("events.jsonl<br/>append-only")]
  end
  subgraph SRV["academy-server (Spring Boot, :8080)"]
    SHELF["System under test (the Shelf)<br/>behind a thin adapter"]
    ING["Event ingester<br/>(offset reader)"]
    RM["Read model<br/>(in memory)"]
    API["REST API + SSE"]
    UI["Server-built pages<br/>(Thymeleaf + htmx)"]
    ING --> RM --> API
  end
  B["Browser"]
  X -- "HTTP + X-Academy-Bug" --> SHELF
  L -- "1. append line (durable)" --> E
  L -. "2. POST /api/events/notify (fast path)" .-> ING
  E -- "read new bytes" --> ING
  API -- "SSE /api/stream" --> B
  UI --> B
```

| Component | Responsibility | Technology | Serves |
|---|---|---|---|
| `academy-core` | Event model, academy-home resolver, `EventLog` (locked append, tolerant reader), no Spring | Plain Java 25, Jackson | FUNCTIONAL-REQUIREMENT-2, FUNCTIONAL-REQUIREMENT-3, FUNCTIONAL-REQUIREMENT-4, FUNCTIONAL-REQUIREMENT-5, NON-FUNCTIONAL-REQUIREMENT-3, NON-FUNCTIONAL-REQUIREMENT-4 |
| `academy-junit` | `@Lesson`, `AcademyListener` (auto-registered via `META-INF/services`), `PlantedBugExtension`, and `ShelfAddress`, the in-process Shelf fallback: it finds the Shelf's JDK HTTP server by reflection on one class name, with no dependency on `academy-shelf` (D26) | JUnit Platform API, JUnit Jupiter extension API | FUNCTIONAL-REQUIREMENT-2, NON-FUNCTIONAL-REQUIREMENT-2 |
| `academy-shelf` | The Shelf, the system under test, on no web framework: one handler that takes a plain request and returns a plain response and decides every answer (its endpoints, seed data, tokens, planted bugs, the bug selection and the bug listing), the localhost guard's rules, and `academy.shelf.http.ShelfHttpServer`, a second thin adapter on the JDK's own HTTP server for the in-process fallback; no other academy module (D25) | Plain Java 25, Jackson, the JDK HTTP server | FUNCTIONAL-REQUIREMENT-18, FUNCTIONAL-REQUIREMENT-20, FUNCTIONAL-REQUIREMENT-21, FUNCTIONAL-REQUIREMENT-22 |
| `academy-server` | Serves the Shelf through a thin adapter that only translates requests and responses, event ingestion, read model, progress and reset API, SSE stream, the server-built pages of the version 1 screens and their screen models (6.7, D27), the jobs the pages ask for (6.8), dev-profile banner, the localhost guard's filter | Spring Boot 4.x (Web MVC), Thymeleaf, htmx 2, plain CSS | FUNCTIONAL-REQUIREMENT-1, FUNCTIONAL-REQUIREMENT-6, FUNCTIONAL-REQUIREMENT-7, FUNCTIONAL-REQUIREMENT-8, FUNCTIONAL-REQUIREMENT-47 to FUNCTIONAL-REQUIREMENT-54, NON-FUNCTIONAL-REQUIREMENT-2 |
| `academy-testkit` | Shared test support, test scope only: `@TestCase` annotation, `EventBuilder`, `SchemaAssert`, golden event-log fixtures, `DocsConsistencyTest` | Plain Java 25, JUnit Jupiter API | Tests only (section 7) |
| `courses/api-rest-assured` | Lesson markdown and lesson tests | JUnit (Jupiter, version managed by Spring Boot 4), REST Assured | Content |
| `./academy`, `academy.cmd`, `.run/Academy.run.xml` | One-command and one-click start | Shell / batch wrapping `./mvnw`; IntelliJ run config | FUNCTIONAL-REQUIREMENT-1, NON-FUNCTIONAL-REQUIREMENT-1 |
| CI isolation guard | Fails the build if data is tracked; fresh-clone job asserts empty progress | GitHub Actions + a JUnit test | FUNCTIONAL-REQUIREMENT-4, NON-FUNCTIONAL-REQUIREMENT-5 |

**Repository layout**

```
kalinka/
├── mvnw, mvnw.cmd, .mvn/wrapper/maven-wrapper.properties
├── academy, academy.cmd            # one command: build + run server
├── .run/Academy.run.xml            # one click in IntelliJ
├── pom.xml                         # parent: spring-boot-starter-parent
├── academy-core/
├── academy-junit/
├── academy-shelf/                  # the Shelf, its planted bugs and its JDK HTTP server, on the JDK and Jackson
├── academy-server/
├── academy-testkit/                # shared test support, test scope only
└── courses/api-rest-assured/
```

## 6. Data and Interfaces

### 6.1 Where data lives (the isolation design)

Learner data never lives inside the repository. The academy home is resolved in this order, first match wins:

1. JVM system property `academy.home`
2. Environment variable `ACADEMY_HOME`
3. `academy.local.properties` at the repo root (gitignored), key `academy.home`; relative paths resolve against the repo root. Values follow `java.util.Properties` rules, where a backslash is an escape character, so a Windows path uses forward slashes (`academy.home=D:/kalinka-dev`) or doubled backslashes (`academy.home=D:\\kalinka-dev`)
4. Default: `${user.home}/.kalinka/profiles/default/`

The repo root is found by walking up from the working directory until the `.mvn` folder is found, so it works whether IntelliJ starts the test JVM in the module folder or the repo root.

**What this gives you:**

- **Learners:** a fresh clone contains no data file and no override file, so they always land on the default profile, empty on first use (FUNCTIONAL-REQUIREMENT-4).
- **The maintainer, as author:** creates `academy.local.properties` once with `academy.home=target/academy-dev`. All manual testing goes there; `./mvnw clean` wipes it. The maintainer's real learner profile in the home folder stays clean too (FUNCTIONAL-REQUIREMENT-5).
- **Upgrades:** because the profile sits outside the clone, `git pull` or even a fresh re-clone keeps progress (FUNCTIONAL-REQUIREMENT-9). Lesson IDs are stable; a renamed item lists its old ID under `aliases:` in front-matter so old events still map.
- **Visibility:** whenever the resolved home is not the default, the server log and the browser show a banner, `DEV PROFILE (development profile): <path>`, so you can never confuse dev data with the learner experience.

### 6.2 Files in the academy home

| File | Written by | Content |
|---|---|---|
| `events.jsonl` | Listener (test JVM) and server | Append-only event log, UTF-8, one JSON object per line |
| `profile.json` | Not written in v1; when a reader needs it, a class in `academy.core.log` writes it | `profileId` (random UUID), `createdAt`, `schemaVersion` |
| `archive/events-<UTC time with milliseconds>.jsonl` | Server on reset and on undo, through `academy.core.log` | A reset moves the log here; an undo moves the reset's log here and the archive back. The name is `events-2026-12-06T10-15-02.123Z.jsonl`, then `-2`, `-3` and so on when it exists; no file is ever overwritten or deleted |
| `logs/kalinka.log`, then `logs/kalinka.1.log` to `logs/kalinka.4.log` | The server's logging library | The server's log, every line masked; rolled at 5 MB, five files at most (NON-FUNCTIONAL-REQUIREMENT-8) |
| `diagnostics/kalinka-<setup or grade>-<UTC yyyyMMdd-HHmmss>.zip` | `./academy diagnose`, through `academy.core.log` | A bundle the person looks at and sends: masked files from the allowed folders only, written all or nothing, never over an existing file (then `-2`, `-3` and so on) |

Only the log package of `academy-core` writes the event log, its archives and the bundles in `diagnostics/`; the server's logging library writes the files in `logs/`; no server class writes a file in the academy home itself. One class writes outside it: `ClipFetcher`, the lesson videos into the clip folder (6.8).

### 6.3 Event schema (v1)

```json
{"v":1,"id":"0193f2c1-…","ts":"2026-11-16T10:15:02.123Z","type":"test.finished",
 "source":"ide","session":"jvm-run-uuid","item":"rest-assured/03-collections-and-pagination/exercise-2",
 "status":"FAILED","durationMs":412,
 "bugs":[{"id":"bug-pagination-off-by-one","verdict":"CAUGHT","hidden":false},
             {"id":"bug-404-returns-200","verdict":"ESCAPED","hidden":false,"hint":"Check the status code on unknown IDs"}],
 "error":{"message":"BugsNotCaught: Lesson 03, exercise 2: 1 of 2 bugs caught"}}
```

| Type | Emitted by | Used for |
|---|---|---|
| `test.finished` | Listener | Item status, first-attempt catch rate, hidden catch rate |
| `lesson.viewed` | Server (browser call) | Funnel: viewed vs attempted |
| `plan.set` | Server | Learner-chosen weekly rhythm |
| `progress.reset` | Server | Marks the boundary after a reset |
| `ide.chosen` (planned) | Server | The learner's saved IDE choice for Open in IDE ([6.8](#68-jobs-the-server-does-for-the-pages)) |
| `ide.opened` (planned) | Server | The first success of Open in IDE, written once ([6.8](#68-jobs-the-server-does-for-the-pages)) |

Rules: every event carries `v` and a unique `id`; `status` is `PASSED`, `FAILED` or `ABORTED` (`ABORTED`: JUnit reported the test as aborted, for example a failed assumption); in v1, `plan.set` may add `days` (ISO day names `MONDAY` to `SUNDAY`, each once, an empty list clears the plan), `time` (`HH:mm`) and `zone` (an IANA time zone ID), and `progress.reset` may add `archive` (the archive's file name, no folder); these fields are optional, and a `plan.set` without them, or with a zone Java cannot read, is read as no plan with one warning; each entry in `bugs` carries `verdict` (`CAUGHT`, `ESCAPED` or `ERRORED`, GRADER-RULE-2 to GRADER-RULE-4) and `hidden`, and hidden bugs are recorded with `hidden: true` but never carry a hint (GRADER-RULE-5); for an item graded against bugs, `status` is the test's result as the IDE shows it, so a run where a bug escaped is `FAILED` with its verdicts in `bugs`, and an item with no `bugs` was not graded (GRADER-RULE-1); the reader skips unknown types and fields, which keeps old logs readable as the schema grows. `error.message` is truncated to 500 characters and the user's home path is replaced with `~`, so a later opt-in export never leaks a username.

### 6.4 Main interfaces

| Method and path | Purpose |
|---|---|
| `POST /api/events/notify` | Listener's fast path: "new lines are in the log". Body `{"id":"<event id>"}` with `Content-Type: application/json`, `X-Academy-Client: academy-junit` and `Origin: <server origin>`; the listener sends it only to a loopback server URL (host `localhost` or `127.0.0.1`) |
| `GET /api/stream` | Server-Sent Events to the browser: each new `test.finished` plus updated progress. A page holds a stream only while it is shown, since over HTTP/1.1, a browser opens at most six connections to one server |
| `GET /api/progress` | Read model ([progress-v1.schema.json](../../contracts/progress-v1.schema.json)): `items`, `counts`, `courses`, `plan` (left out without a plan) and `devProfile` (left out for the default home) |
| `POST /api/progress/reset` | Archive `events.jsonl`, start a new log, emit `progress.reset` with the archive's name |
| `POST /api/progress/undo-reset` | No body. Only while the log holds just the `progress.reset` line: the reset's log is archived and the named archive moves back; otherwise `409` with a plain message, and nothing changes |
| `POST /api/plan` | Store the learner's weekly rhythm: `{"days":[...],"time":"HH:mm","zone":"<IANA ID>"}`, appended as `plan.set` |
| `GET /api/skill-card` | The skill card: each lesson's claim and the bugs caught, the final project, the course total, the card as plain text and the credit "Kalinka, by Stoyan Topchiyski"; nothing is signed |
| Shelf endpoints (`/shelf/**`) | The system under test; header `X-Academy-Bug` selects a planted bug, and an unknown value is answered with `400`. Every answer, a refusal of the localhost guard included, carries `X-Academy-Identity: kalinka` |
| `GET /actuator/health` | Server health; its answer carries `X-Academy-Identity: kalinka`, which tells the grading engine that the program on the port is Kalinka (D26) |
| `GET /shelf/bugs?item=<item id>` | The planted bugs of an item in catalog order, for the grading engine: each with `id`, `hidden`, and `hint` only when it is not hidden |
| `GET /api/setup` (planned) | The setup check ([6.8](#68-jobs-the-server-does-for-the-pages)): one row per fact, each worked or failed with its fix field; no absolute path and no home path |
| `POST /api/ide/choice` (planned) | Save the learner's IDE choice as an `ide.chosen` event ([6.8](#68-jobs-the-server-does-for-the-pages)) |

**Authentication:** none. The server binds to `127.0.0.1` only, so nothing on the network can reach it. Binding to 127.0.0.1 alone does not stop a browser page from sending requests to localhost, so the server also rejects, on every path, any request whose `Host` header is not `localhost` or `127.0.0.1` with the configured port, and any request carrying a foreign `Origin`. On every path except `/shelf/**`, a state-changing request also needs a matching `Origin` and the custom header `X-Academy-Client`; `/shelf/**` (the Shelf the lessons test, whose REST Assured requests send no `Origin`) needs only the first two checks, as the maintainer decided (FUNCTIONAL-REQUIREMENT-23, DESIGN-CHANGE-01; tests in the [security spec](../testing/non-functional/security.md)).

### 6.5 Door left open for other languages (not in scope before the course 2 decision)

Future tracks (C#, Python, TypeScript) must not require Java. Two rules, both cheap now, keep that door open:

1. **The event contract is language-neutral.** The `events.jsonl` format is published as a JSON Schema file (`contracts/event-v1.schema.json`), and the notify call is plain HTTP. A future pytest plugin, Vitest reporter or xUnit logger only has to append the same lines and call the same endpoint. The Shelf is already language-neutral, since it is just HTTP, and the planted-bug header works from any client.
2. **Nothing learner-facing assumes Java except the Java track itself.** Lesson IDs, the lesson contract, academy-home resolution rules and the UI are defined in the schema and docs, not in Java types.

The remaining Java dependency for a Python or TypeScript learner would be the server itself. The planned fix, decided later, is to ship the server as a GraalVM native executable per OS (Spring Boot 4.1 supports native images with GraalVM 25), so non-Java learners run one binary with no JDK. Native image cannot cross-compile, so this needs a CI build per OS. Do not build any of this before the Java track has proved itself with learners.

### 6.6 Exercises graded against bugs: what the learner sees

`PlantedBugExtension` runs an exercise once against the bug-free Shelf and, when that run passes, once per planted bug. A bug run is judged the other way round: an assertion failure means the bug was **caught**, a green run means the bug **escaped**, and a crash or a timeout counts as neither. JUnit reports one result per exercise, so the exercise is green in the IDE only when the test is both correct and sharp. Otherwise it is red, and its output lists each bug with its verdict and, for a bug that escaped, the hint, which matches what the browser shows. When the test fails against the bug-free Shelf, no bug run happens and the learner sees their own failure.

A test still works when the learner never started the server (the "works without the browser" rule). An explicit `academy.server.url` is used as it is, and a failure there is never replaced by anything else. Without one, `ShelfAddress` checks the default address `http://localhost:8080` once per test run, before the first request of the first lesson test, with one `GET /actuator/health` that carries no credentials. An answer with `X-Academy-Identity: kalinka` is the Kalinka server, and the tests use it. When nothing answers, the Shelf starts inside the test JVM on a free port of 127.0.0.1, with one short info line. When another program answers, the Shelf starts the same way, with exactly one warning that names the address. When the Shelf is not on the test classpath, one message says how to start the server, and the test fails as it does with no server; another program on the default address is then sent nothing after the check, since the `systemUnderTest` spec would send it the admin password. The run uses one address for every test and every bug run. The listener closes the in-process Shelf when the run ends, and its one thread is a daemon thread, so it never keeps an IDE run from finishing. The listener tells the server about new results at the same address the tests use: the explicit `academy.server.url`, or the server address the check settled on. While the Shelf runs in process, or when no address may be used, it sends no notify and says nothing about a missing server; the event log still records every result.

### 6.7 The screen contract

The version 1 screens are Today, Lessons, a lesson page, Results, Guides, Skill card, Help, About, settings in the header, and the Shelf page. Each screen has a screen model that the server builds in Java, and the page renders it (D27, D28). Four rules hold for every screen:

1. A page shows only the fields of its screen model, which the server builds in Java.
2. Every word comes from the product: the [word list](../../contracts/word-list.md), the product's Java message sources, the lesson front-matter, or a file the product reads (the Shelf API specification, the funding file, lesson markdown). A template holds no sentence and no product word. A string that is not decided yet is named here by its field and its source only.
3. Numbers are counts from the read model, never percentages and never typed.
4. Every state is a value the model holds, never worked out in a template.

"Planned" marks a field or a source named here and built later: the jobs of 6.8 with the server jobs (S17 in the [pending test list](../../academy-testkit/src/test/resources/pending-test-ids.txt)), the screen models with the page foundation (S18). The test conditions are in the [screen contract spec](../testing/test-design/screen-contract.md#screen-facts).

**The header and its banners, on every page**

| Fact | Source | States | Test condition |
|---|---|---|---|
| The menu: Today, Lessons, Results, Guides, Skill card, Help, About, in that order; settings in the header | The header model's menu field (`HeaderModel`, `MenuEntry`); its words from the product's message source (`messages.properties`). Planned: settings in the header | The page the learner is on is marked; only a page that is built has an entry | TEST-CONDITION-CONTRACT-01 |
| The server state | The header model's state field (`HeaderModel`): running when the server renders the page. The page script (`kalinka-live.js`) then sets it from the live stream (`GET /api/stream`) and `GET /actuator/health` | Running (the server answers); reconnecting (the server answers and the live stream dropped); stopped (the server does not answer) | TEST-CONDITION-CONTRACT-02 |
| The running text "Kalinka is running" and the stopped text "Kalinka has stopped. Press Start Kalinka in your IDE." | The product's message source (`messages.properties`); both texts are in every page from the moment it is rendered, because a stopped server cannot send words | Shown or hidden, by the server state; reconnecting shows the running text | TEST-CONDITION-CONTRACT-03 |
| The dev profile banner | `devProfile` of `GET /api/progress` (`ProgressView`) | Present or absent | TEST-CONDITION-CONTRACT-04 |

**Today**

| Fact | Source | States | Test condition |
|---|---|---|---|
| Setup, step 1 | Planned: the setup check (6.8) | Complete when every row worked; otherwise the first failed row's fix field | TEST-CONDITION-CONTRACT-05 |
| The next item | The lesson catalog (`LessonCatalog`) and each item's `complete` (`ItemSummary` in `GET /api/progress`), built in `NextItemModel`; the page answers at `GET /` and `GET /today`, and loads it from `GET /today/next-item`, and again on each `progress` or `resync` event of the live stream | The first exercise, in lesson and item order, that is not complete, named by its number among its lesson's exercises, its lesson's title a link to the lesson page; none when every exercise is complete | TEST-CONDITION-CONTRACT-06 |
| The run shortcut and the start command | Planned: the saved IDE choice and the setup check's start command (6.8) | The chosen IDE's run shortcut, or none; `academy.cmd` on Windows, `./academy` elsewhere | TEST-CONDITION-CONTRACT-07 |
| The server banner | The header's server state | As the header | TEST-CONDITION-CONTRACT-02 |

**Lessons**

| Fact | Source | States | Test condition |
|---|---|---|---|
| Each lesson's title | The lesson front-matter `title` (`Lesson`), a link to the lesson page `GET /lessons/{course}/{lesson}`; the page loads its list from `GET /lessons/list`, and again on each `progress` or `resync` event of the live stream | | TEST-CONDITION-CONTRACT-27 |
| The state of each exercise | `attempts` and `complete` of the item (`ItemSummary`), worked out in Java (`LessonsModel`); only exercises are listed, each named by its number among its lesson's exercises, an exercise of the final project marked so | Not started (no attempt); in progress; complete | TEST-CONDITION-CONTRACT-08 |
| Items complete of items total | `itemsComplete` and `itemsTotal` of the course (`CourseProgress`) | Two counts, exactly as the answer holds them | TEST-CONDITION-CONTRACT-09 |

**A lesson page**

| Fact | Source | States | Test condition |
|---|---|---|---|
| Title and claim | The lesson front-matter `title` and `claim`, word for word (`LessonPageModel`); the page is `GET /lessons/{course}/{lesson}`, and a lesson the catalog does not hold answers 404 | | TEST-CONDITION-CONTRACT-10 |
| The prediction | The pointer field of `LessonPageModel`: the first prediction comment above the TODO in the learner's test file, as file name:line, from the exercise locator below | Present when the lesson has a prediction item and its test file a prediction comment; nothing stored or scored | TEST-CONDITION-CONTRACT-10 |
| Where to write each exercise's test | The exercise locator (`ExerciseLocator`), which reads the course's own test files under `src/test/java`: the one file whose `@Lesson` line names the exercise, and in it the first TODO comment before the method ends, or the `@Lesson` line when there is none. It skips a build folder, a folder whose name starts with a dot and a file whose real path lies outside the course folder, as the Open in IDE checks do; its answer (`ExercisePlace`) holds strings and numbers only, never an absolute path. The page shows the copy line, file name:line, beside the exercise | Present when exactly one file names the exercise; none for no file, two files or a file it cannot read | TEST-CONDITION-CONTRACT-12 (its copy line) |
| The clips | The course's clip list (`ClipList`) and the video files in the clip folder (`ClipFolder`), put together in `LessonClips` as one `ClipOnPage` per clip: the step's name, the length, the two addresses and the words from its captions. The download fills the clip folder (6.8) | Shown exactly while the video is in the clip folder with the size and the checksum the list states. Any other step shows nothing, so a lesson with no clip looks finished. One clip is open at a time and only the learner starts it; captions are on; the words are one press away and show by themselves when the browser cannot play the clip. That a clip was watched is recorded nowhere | TEST-CONDITION-CONTRACT-11 |
| The course videos | The video download job (`ClipDownload`, 6.8), as one `VideosModel` for Today, Lessons and each lesson page | On Today a question with a ticked box, until it is answered once; on Lessons and a lesson page a quiet offer while a video is missing; everywhere a line while the download runs, a line with another try when it failed, and nothing once every video is here. The size, and what GitHub sees, stand beside each button that asks for the videos first | TEST-CONDITION-JOBS-04, TEST-CONDITION-JOBS-08 |
| Open in IDE | A button beside each exercise that has a place sends `POST /lessons/{course}/{lesson}/exercises/{number}/open`. The server looks up the lesson and the exercise (404 when there is none), takes the file and line from the exercise locator, never from the browser, and hands them to the Open in IDE job (6.8). The page shows the job's answer (`OpenAnswer`: result, reason, IDE, file name, line) as `OpenOutcomeModel`. The system comes from the server's own `os.name` property (`SystemName`) until the setup check reports it. Planned: the first success remembered | Opened: nothing extra. Starting: one line naming the IDE. Failed or no IDE found: the reason in plain words and the copy line, file name:line, with the Go to File keys of the answer's IDE for the system, or no keys when it names none. Always, under each button: the "Didn't open?" help, with the keys of both IDEs. An exercise with no place has no button and no help | TEST-CONDITION-CONTRACT-12 (its lesson page half) |
| The run shortcut | As on Today | As on Today | TEST-CONDITION-CONTRACT-07 |

**Results**

| Fact | Source | States | Test condition |
|---|---|---|---|
| Each planted bug | `lastBugs` of the item (`BugView`: id, verdict, hidden, hint), built in `ResultsModel`; the page is `GET /results` and loads its list from `GET /results/list`, and again on each `progress` or `resync` event of the live stream | Caught; escaped, with its hint when the bug is visible; errored. Only caught counts | TEST-CONDITION-CONTRACT-13 |
| The caught message | Planned: the `failure` of a caught bug in its `test.finished` event (FUNCTIONAL-REQUIREMENT-46) | Shown only on a visible caught bug | TEST-CONDITION-CONTRACT-13 |
| The run state | `lastStatus` and `lastBugs` of the item (`ItemSummary`), worked out in Java by the rules of 6.3 (`RunState` of `ResultsModel`) | Graded; not graded (status `FAILED` and no `bugs`: the run on the bug-free Shelf failed, GRADER-RULE-1); errored (status `ABORTED`). A run that was not graded or errored counts no bug as caught | TEST-CONDITION-CONTRACT-14 |
| A hidden bug | `hidden` of the bug | Shown by its ID only: no hint, no message | TEST-CONDITION-CONTRACT-15 |
| The drop | Planned: a field per exercise, from its best run and its latest graded run | Present with both counts, or absent (the claim rule below) | TEST-CONDITION-CONTRACT-16 |
| Live or stale | The header's server state; the page holds both texts and the stylesheet shows one | Live while running; stale while reconnecting or stopped | TEST-CONDITION-CONTRACT-17 |
| Open in IDE | Planned: as on a lesson page | As on a lesson page | TEST-CONDITION-CONTRACT-12 |

Each run names its item: an exercise by its lesson's title, a link to the lesson page, and its number; any other item by its ID. Attempts and the last status are `attempts` and `lastStatus` of the item (`ItemSummary`).

**Guides**

| Fact | Source | States | Test condition |
|---|---|---|---|
| The guide body | The lesson markdown, sanitized in Java; the model adds no sentence of its own | | TEST-CONDITION-CONTRACT-18 |

**Skill card**

| Fact | Source | States | Test condition |
|---|---|---|---|
| Each claim | `GET /api/skill-card` (`LessonClaim`: lesson, title, claim, caught, total, hidden caught, earned), counted from each exercise's best attempt | Earned or not | TEST-CONDITION-CONTRACT-19 |
| The drop beside a claim | Planned: the drop field of Results | Present with both counts, or absent; it never takes the claim away | TEST-CONDITION-CONTRACT-19 |
| Course complete | `lessonsEarned` of the course total (`CourseTotal`) against the course's lesson count | Complete exactly when the two are equal (eight for course 1), each claim with its evidence; the final project (`FinalProject`) on its own line; no field counts runs, attempts or days | TEST-CONDITION-CONTRACT-20 |

**Help**

| Fact | Source | States | Test condition |
|---|---|---|---|
| Ask a person | Planned message source: questions are answered in English, Bulgarian questions are welcome | | TEST-CONDITION-CONTRACT-21 |
| The feedback address | Read from the product's file, `diagnose/grade-dispute-notice.txt` in `academy-server` | | TEST-CONDITION-CONTRACT-21 |
| The diagnose command | The setup check (6.8), for the system it reports | | TEST-CONDITION-CONTRACT-21 |

**About**

| Fact | Source | States | Test condition |
|---|---|---|---|
| What Kalinka values (three) and what it promises (four) | Planned: one product source | | TEST-CONDITION-CONTRACT-22 |
| The download promise | The same source, word for word: "Kalinka downloads only its own course files, checks every one, and never sends anything about you." | | TEST-CONDITION-CONTRACT-22 |
| The giving section | The giving links job (6.8) | One line per valid link; absent when the job reports none | TEST-CONDITION-CONTRACT-22 |

**Settings, in the header**

| Fact | Source | States | Test condition |
|---|---|---|---|
| Reset | `POST /api/progress/reset` | Asks for confirmation first | TEST-CONDITION-CONTRACT-23 |
| Undo | `POST /api/progress/undo-reset` | Offered only while the server accepts it | TEST-CONDITION-CONTRACT-23 |
| Sound | Planned setting | Off by default; one optional catch sound | TEST-CONDITION-CONTRACT-23 |
| The IDE | Planned: the saved IDE choice (6.8) | The chosen IDE, or none | TEST-CONDITION-CONTRACT-23 |

**The Shelf page**

| Fact | Source | States | Test condition |
|---|---|---|---|
| Each endpoint | The endpoint rows of the [Shelf API specification](../../courses/api-rest-assured/shelf/shelf-api.md), in their order | | TEST-CONDITION-CONTRACT-24 |
| Each example | The Shelf's seed data | | TEST-CONDITION-CONTRACT-24 |

**Every screen model**

| Fact | Source | States | Test condition |
|---|---|---|---|
| Numbers | The read model | Counts only; no percentage, no typed number | TEST-CONDITION-CONTRACT-25 |
| States and controls | The screen model | Every state and control a page shows is a model value; no prototype-only control | TEST-CONDITION-CONTRACT-26 |
| Words | Rule 2 above | A field with no source is not shown; no word the word list replaces; no time promise | TEST-CONDITION-CONTRACT-27 |
| The weekly rhythm | None: no screen model reads `plan` | Never shown | TEST-CONDITION-CONTRACT-28 |

**The claim rule.** The best run counts for a claim: the skill card already counts each exercise's best attempt. The drop is a fact per lesson: the latest graded run of one of its exercises caught fewer planted bugs than that exercise's best run. It shows both counts beside the claim and never takes the claim away. A latest run that was not graded or errored shows its own run state, not a drop. The boundaries: latest equal to best, no drop; one fewer, a drop; zero, a drop; one more, a new best and no drop.

### 6.8 Jobs the server does for the pages

For the version 1 jobs only, the page asks, the local server does the job and reports worked or failed, and a failure carries a fix field that the page shows (D29). The test conditions are in the [screen contract spec](../testing/test-design/screen-contract.md#server-jobs); the security rules are [SECURITY-11 to SECURITY-21](../testing/non-functional/security.md#test-conditions).

**The setup check** (planned, `GET /api/setup`; it grows from the environment report of the diagnose command, `EnvironmentReport`)

- Starts: when Today or Help asks, and on the first start.
- Reports one row each: the system name (Windows, Mac or Linux, read and never typed), the Java version, the IDE found, port 8080, the start command (`academy.cmd` on Windows, `./academy` elsewhere), the lesson videos, and the diagnose command for that system. Each row worked or failed; a failed row carries its fix field. A skipped line of the funding file and a blocked video are named in the report.
- Security: no absolute path and no home path in the report (SECURITY-16).
- Tests: TEST-CONDITION-JOBS-01 to TEST-CONDITION-JOBS-03, TEST-CONDITION-JOBS-18.

**The lesson video download** (built, D30 and D32: `ClipDownload`, `ClipFetcher`)

- Starts: when the learner presses the button on Today with the box ticked, or the offer on Lessons or a lesson page, and never by itself. It runs in the background; the pages answer meanwhile. That the learner was asked is remembered by an empty file, `asked`, in the course's clip folder: for every progress profile of the computer, and a reset of progress does not ask again. The button sends `POST /videos`, which passes the localhost guard like every state-changing request; while the download runs, the page asks `GET /videos/progress`.
- The clip list (built): `courses/api-rest-assured/lessons/clips/clips.yaml`, in the repository, one entry per clip: the lesson's item it shows, its version, its length, its size and its SHA-256. The file name follows from the item and the version, so a fixed clip is a new file. The captions sit beside the list, under the clip's name. Each entry names the tag of the release that holds its video, a tag that starts with `clips-`.
- Where the files live: `<user home>/.kalinka/clips/<course>/`, outside every progress profile, because they are course files, not learner data. Tests give the job a temporary folder; no test reads or writes the real `~/.kalinka/`.
- Writing: one class writes, `ClipFetcher`. Each file is written under a temporary name and renamed to its name from the clip list only after its size and its checksum match; the free space is checked against the sum of the missing videos before the first request; reading stops at the listed size; the saved name never comes from the server; what a stopped server left unfinished is removed at the next start. Once every file matches, the job makes no request again, and the videos play offline.
- Hosts: https only. First `github.com`, for this repository's release download path only (`/topchiyski/kalinka/releases/download/<tag>/<file>`), then at most one redirect, to a host under `githubusercontent.com`, where GitHub keeps release files. Any other redirect is refused before its host is asked. The address GitHub redirects to is signed, so it is never logged or shown; the log names its host only. No setting changes these hosts.
- The request carries no cookie, no authorization header, no query string of Kalinka's own and no field about the learner; it names itself `Kalinka`. The address GitHub redirects to carries GitHub's own signature in its query. GitHub sees what any download shows it: the internet address the request comes from.
- States a page reads (`DownloadState`): unasked, waiting, running, failed, complete, with the number of videos that are here. A video that does not arrive costs only its own clip; the log says why.
- Not built: deleting the old file of a fixed clip, and the row of the setup check. A fixed clip itself is a new name in the list, so the offer comes back after an update; Kalinka never asks GitHub whether something is new.
- Security: SECURITY-14, SECURITY-20, SECURITY-21. Tests: TEST-CONDITION-JOBS-04 to TEST-CONDITION-JOBS-08.

**Open in IDE** (built)

- `POST /api/ide/open` asks for a course file at a line; `GET /api/ide/found` lists the IDEs found. A lesson page's button reaches the same job through the page's own address (6.7). The answer holds result, reason, IDE, file name and line. The server opens only files inside the course folder, answers only this computer and Kalinka's own page, runs only a program from its own table and builds the arguments itself. The must-have security test is `OpenInIdeSecurityTest`, with `ProcessLauncherTest` ([Open in IDE test design](../testing/test-design/open-in-ide.md)); security: SECURITY-11 to SECURITY-13, SECURITY-16 to SECURITY-19.
- Planned, the saved IDE choice: `POST /api/ide/choice` passes the localhost guard like every state-changing request and names an IDE from the server's own table (`intellij` or `vscode`), never a program or a path; anything else is refused and nothing is written. It writes an `ide.chosen` event through `academy.core.log`, like every event. The finder then asks the IDE running now, then the saved choice, then the installed IDEs, and last gives the plain message.
- Planned, the first success: the first "opened" answer writes an `ide.opened` event, once. Nothing about the choice or the success is kept in the browser.
- The two planned events join `contracts/event-v1.schema.json` when they are built. Tests: TEST-CONDITION-JOBS-14, TEST-CONDITION-JOBS-15.

**The giving links** (planned)

- Read at run time from `.github/FUNDING.yml`, the file GitHub reads for its sponsor button, so one file feeds both; it is not in the repository yet.
- Its shape: account names under fixed platform keys (for example `github` and `buy_me_a_coffee`), and links only under `custom`. A platform key's link is built from a fixed pattern per key held in Kalinka; each pattern is an https link whose host is on the same allow list, so every link shown passes SECURITY-15. The key list and the patterns are read from GitHub's documentation before the job is built. A `custom` entry must be an https link whose host is on the allow list, planned at `academy-server/src/main/resources/giving/allowed-hosts.txt`.
- An unknown key or a failing line is skipped and named in the setup check, never shown. No file, or no valid line, gives About no giving section, and nothing is invented. Each channel is one line in the file, so adding or removing one changes nothing else.
- Security: SECURITY-15. Tests: TEST-CONDITION-JOBS-09 to TEST-CONDITION-JOBS-13.

**The first start**

- Built: `./academy` and `academy.cmd` start the server and open the browser (the launcher, `tools/launcher/Academy.java`), unless `--no-browser` is given or the system has no display.
- Planned: the browser opens on Today, and on a start with a profile that holds no progress the server asks the Open in IDE job to open lesson 01; a failure there shows on Today with the copy line and stops nothing. A preselected "Start Kalinka" run setting for IntelliJ IDEA and for Visual Studio Code runs the same start as the terminal command; the committed `.run/Academy.run.xml`, named "Start Kalinka", is for IntelliJ IDEA and starts the server class only today. The terminal command stays as a backup, read from Kalinka for the system the setup check reports.
- Tests: TEST-CONDITION-JOBS-16, TEST-CONDITION-JOBS-17; every job reports worked or failed with its fix field, TEST-CONDITION-JOBS-18.

## 7. Quality Strategy

| Level | Covers |
|---|---|
| Unit (`academy-core`) | Home resolution order (all 4 sources), tolerant reader (corrupt line, unknown type, truncated last line), path redaction |
| Integration (`academy-core`) | Two JVM processes appending 1,000 events concurrently: no interleaved lines, no loss |
| Integration (`academy-server`) | Ingest by offset, dedupe by event ID, SSE delivers within 1 s, reset archives the log |
| Contract (`academy-junit`) | The listener's JSON matches the reader's schema (shared fixtures) |
| End to end (CI) | Fresh clone on Linux, macOS, Windows: `./academy` starts, one lesson test runs, an event appears, the browser endpoint reports it, and `GET /api/progress` on a clean clone reports zero |
| Isolation guard | A build test fails if `git ls-files` contains `*.jsonl` outside the two fixture folders (`academy-testkit/src/main/resources/fixtures/logs/` and `*/src/test/resources/fixtures/`, TEST-DECISION-08), `academy.local.properties`, or anything under `.kalinka` |

Every test that touches the event log uses JUnit `@TempDir` passed via `academy.home`, so the build itself never writes to your real profile.

**Concurrency control:** two writers exist (test JVM and server). Each append takes an exclusive `FileChannel` lock across processes, plus an in-JVM lock because JUnit can run tests in parallel threads, and writes one complete line in a single call. The server reads only from its last known offset; the notify call is a hint, and a 2-second poll covers the case where a notify is lost. Do not rely on Java's `WatchService` for the fast path: on macOS it is commonly reported to poll with multi-second delays (`UNVERIFIED` for current JDKs), which would break NON-FUNCTIONAL-REQUIREMENT-2.

**Observability:** structured log line per ingested event in dev profile; `GET /actuator/health`; the banner for non-default homes.

**Failure modes:**

| Failure | Mitigation |
|---|---|
| Server down while tests run | Listener still appends to the file; server ingests on next start |
| Crash mid-write | Reader skips the incomplete last line and warns |
| Antivirus or Windows file locking delays an append | Lock with timeout and retry; on final failure, the listener prints a warning and the test result is unaffected |
| Learner deletes the home folder | Treated as a fresh start; nothing breaks |

## 8. Delivery Plan

Each slice ends at the product milestone it serves: walking skeleton, planted-bug engine and content linter, course 1 complete, browser polish.

| Slice | Scope | Exit criteria | Effort |
|---|---|---|---|
| 1. Walking skeleton (milestone: walking skeleton) | Maven multi-module + wrapper, `academy-core` event log + home resolver, listener appending and notifying, server ingest + SSE to a plain HTML page, `./academy` script, isolation guard + fresh-clone CI on 3 OSes | Click a test in IntelliJ: a line appears in the profile and the page updates in under 1 s; a fresh clone shows zero progress in CI | M |
| 2. Engine that grades against bugs (milestone: planted-bug engine and content linter) | The Shelf with bug selection, `PlantedBugExtension` with inverted reporting, in-process Shelf fallback | Lesson `rest-assured/01-first-request` runs with its 6 catalog bugs; caught and escaped bugs show correctly in IDE and browser | L |
| 3. Progress model (by the course 1 complete milestone) | Read model, `/api/progress`, reset with archive, `plan.set`, dev banner | Progress survives restart and `git pull`; reset is undoable | M |
| 4. Real UI (milestone: browser polish) | Server-built pages: Thymeleaf templates with htmx 2 and plain CSS, served by `academy-server` (D27); the first build slice proves htmx live update on the existing event stream before any screen is built on it | The version 1 screens of 6.7, each rendered from its screen model, with the jobs of 6.8 | L |

**Riskiest assumption, proven by slice 1:** that the test JVM to file to server to browser path stays under 1 s on all three operating systems.

## 9. Risks

| Risk | Likelihood | Impact | Mitigation | Early warning |
|---|---|---|---|---|
| Two-JVM append corrupts lines on Windows | Medium | High | Cross-process lock + single-call line writes + concurrency integration test on Windows CI | Windows CI job flaky on the concurrency test |
| Author data leaks into a commit | Low | High | Data outside repo by default, gitignored override, CI guard | Guard test ever fires |
| Learners lack JDK 25 (fewer machines have it preinstalled than 21) | Medium | Medium | The README's first step names JDK 25; `./academy` checks `java -version` and prints exact fix | People who run the course cold get stuck before first green (fewer than 5 of 10 within 30 minutes) |
| REST Assured or its Groovy dependency breaks on Java 25 | Medium | High | Use the latest REST Assured (its core module no longer depends on Groovy directly); never pin old 5.3.x, which pulls a Groovy whose ASM cannot read Java 25 classes; run lesson tests on JDK 25 in CI from slice 1 | First CI run on JDK 25 fails with an ASM or class-version error |
| Frontend build pulls Node into the learner path | Medium | Medium | Slice 1 to 3 use a plain HTML page; slice 4 builds server-built pages with Thymeleaf, htmx 2 and plain CSS (D27): no Node for learners or for Kalinka's own screens; the bug world practice apps are built ahead of time and served as finished files | First-run time over 2 minutes |
| Spring Boot 4.2 GA mid-build changes APIs | Low | Low | Stay on 4.1.x until 4.2.1; upgrade in one PR | Deprecation warnings on 4.2 RC |
| Schema change strands old logs | Low | Medium | `v` field, tolerant reader, never rewrite history | Reader warnings in dev log |

## 10. Decision Log

| # | Decision | Alternatives rejected | Reason |
|---|---|---|---|
| D1 | Maven 3.10.x via Maven Wrapper 3.3.4 | Gradle wrapper (earlier plan); Maven 4 RC | Author's choice and strongest tool; huge Java QA familiarity. Gradle would not remove the local-JDK requirement either (its launcher needs an installed JVM), so the choice costs no learner friction. Mitigation for both: IntelliJ's JDK download and a version check in `./academy`. Maven 4 is not GA. |
| D2 | JSON Lines append-only event log as the single source of truth | CSV, H2, SQLite | Crash-safe appends, nested bug data, human-readable, zero dependencies; read model rebuilt in memory |
| D3 | Academy home outside the repo, default `~/.kalinka/profiles/default/`, shared by all clones on the machine | Gitignored folder inside the repo; one profile per clone | Nothing to accidentally commit; `git clean` can't wipe progress; progress survives re-clone and upgrades; author confirmed sharing across clones |
| D4 | Author isolation via gitignored `academy.local.properties` pointing into `target/` | Maven profile flag; separate branch | Zero effect on learners; wiped by `mvn clean`; same pattern as other gitignored local settings files |
| D5 | File is the durable channel; HTTP notify is only a latency hint | HTTP-only reporting; file watching | Tests record results even with no server; meets NON-FUNCTIONAL-REQUIREMENT-2 without depending on `WatchService` |
| D6 | Inverted reporting for planted-bug runs | Report caught bugs as red failures | IDE and browser agree: green means the test is correct and catches the bugs |
| D7 | Language-neutral event contract (JSON Schema + HTTP notify) | Java-only event classes as the contract | Keeps future C#, Python and TypeScript tracks possible without redesign; costs one schema file now |
| D8 | Java 25 LTS baseline | Java 21 | The maintainer's preference; current LTS; Spring Boot 4.x and GraalVM 25 native images support it. Cost: fewer learners have it preinstalled, and REST Assured's Groovy dependency needs a current version |
| D9 | Version policy: Java runtime = latest LTS only (25 now, next LTS when it ships); frameworks and libraries = latest GA after its first patch; never preview features, release candidates or milestones in the learner path | "Latest of everything" (would mean non-LTS Java 27, replaced in March 2027, and possibly beyond Spring Boot's supported range) | No forced six-monthly upgrades; no `--enable-preview` flags in run configurations; lessons using 25-only features are tagged "needs Java 25" |
| D10 | Product and repository name `kalinka` (`github.com/topchiyski/kalinka`, data folder `~/.kalinka/`); internal identifiers keep `academy` (`./academy`, `academy.junit`, `academy.home`, `ACADEMY_HOME`, `X-Academy-*`, `academy-*` modules) | Rename every identifier to `kalinka` | "Academy" is generic and survives a future rebrand; renaming identifiers would touch every lesson and test for no learner benefit. |
| D24 | The Shelf and its planted bugs live in their own module, `academy-shelf`, which depends on no other academy module (and, since D25, on no web framework); `academy-server` imports the Shelf's Spring wiring explicitly (its `ShelfConfiguration`, which lives in `academy-server` since D25) | A classifier on the server's repackaged jar, so a plain server jar stays usable as a library | A test JVM can load the Shelf without the server, which the in-process fallback needs. The classifier would rename the jar that `./academy` runs and would put the whole server, with ingestion and the stream, on a learner's test classpath. |
| D25 | The Shelf is framework-neutral. One handler in `academy-shelf` takes a plain request (method, path, query, headers, body), returns a plain response (status, headers, body) and decides every answer: the planted bug a request selects, the bug listing, reset, tokens, the media type and charset of each answer, and the answers for a missing path, a wrong method, an unacceptable media type or an unreadable request body type, which keep the shape the earlier Spring answers had. Each HTTP server reaches the Shelf through an adapter that only translates a request in and a response out: today the Spring adapter in `academy-server`, next the JDK's own HTTP server for the in-process fallback (TEST-CONDITION-ARCHITECTURE-16) | B: start a Spring context in the learner's test JVM for the in-process fallback | Option B would put Spring and Tomcat on every learner's test classpath, add a context start to every graded run, and let Spring's versions meet the versions a learner's project chooses. With one handler, both servers give the same bytes because one class decides. Two answers differ from the earlier Spring ones, by the maintainer's decision: a client that asks for HTML gets the JSON error body instead of an HTML error page, and Spring's `Content-Disposition` header for paths that end like a file name is no longer sent. |
| D26 | The grading engine finds the in-process Shelf by reflection on one class name, `academy.shelf.http.ShelfHttpServer` (a static `start()`, then `baseUrl()` and `close()`), and confirms the Kalinka server by the header `X-Academy-Identity: kalinka` on its health answer and on every `/shelf/**` answer. The course module has `academy-shelf` in test scope, so a learner's test classpath gains the Shelf and the JDK HTTP server and nothing else | A `ServiceLoader` service; a compile dependency of `academy-junit` on `academy-shelf`; a signature in the health answer's body | Reflection on one name keeps `academy-junit` free of the Shelf (TEST-CONDITION-ARCHITECTURE-03), and one test fails if the name and the class drift apart. A `ServiceLoader` service would add a provider file and an interface to share for one implementation. A header is checked without reading or parsing a body, needs no credentials, and a program that is not Kalinka does not send it by chance. |
| D27 | The version 1 screens are server-built pages: Thymeleaf templates plus htmx 2 (pinned to 2.x, served from Maven or as one file checked against its checksum, never from a content delivery network) and plain CSS; no Node for learners or for Kalinka's own screens. React is used only for the bug world practice apps, built ahead of time and served as finished files. The first build slice proves htmx live update on the existing event stream before any screen is built on it. Verdict and claim text are rendered in Java and tested with AssertJ and the mutation gate. Decided 13 Dec 2026 | A single-page app (React, Vite and Tailwind) with its built bundle committed; htmx from a content delivery network | Server-built pages keep every word and state in Java, where AssertJ and the mutation gate test them; no Node enters any learner path or the build of Kalinka's own screens; a pinned htmx from Maven or from a checked file works offline and cannot change under the learner. Cost: interactions stay simple, which the version 1 screens need. The decision is hard to undo, so it came before any page code. |
| D28 | The screen contract ([6.7](#67-the-screen-contract)): a page shows only the fields of its screen model, built in Java; every word comes from the product (the word list, the product's message sources, lesson front-matter or a file the product reads), and a template holds no sentence; numbers are counts from the read model, never percentages; every state is a value of the model | Templates that hold their own words and work out states from raw answers; a model built in the browser | One place for every fact a page shows, tested in Java; no page invents a word, a state or a number, so two pages cannot disagree about one fact. |
| D29 | The page asks, the local server does the job and reports worked or failed with a fix ([6.8](#68-jobs-the-server-does-for-the-pages)), for the version 1 jobs only: the setup check, the video download, Open in IDE, the giving links and the first start | The browser does the job itself (downloads files, reads the funding file, opens the IDE through a custom URL scheme) | The server can check paths, hosts and checksums, and those checks are tested in Java; a browser page cannot open an IDE at a file and line safely, and a page that fetched files would need network rights on the learner's machine. |
| D30 | Lesson videos are release files, never in git: a checksum list in the repository, a download in the background on the first start from two hosts only (`github.com` for this repository's release download path, and GitHub's asset host, `UNVERIFIED`), https only, at most one redirect, each file kept in `<user home>/.kalinka/videos/<course>/` only after its checksum matches, offline after ([6.8](#68-jobs-the-server-does-for-the-pages)) | Videos in git or in Git Large File Storage; a video site; one release host with every redirect refused | Git history stays small and a clone stays fast; a video site would see the learner; GitHub answers a release download with a redirect to its asset host, so refusing every redirect would block every download. Cost: the asset host's exact name is checked before the download is built. D31 and D32 changed the list, the folder, the start and the file host. |
| D31 | A lesson's videos are short clips at its steps: at most three in a lesson, at its real incident, its theory and its examples, never at an exercise. A step shows a quiet button only while its clip can play. The clip list replaces D30's checksum list and `clips` its folder `videos`; the rest of D30 stays | One long video per lesson; a player on every lesson page that waits for its file | A clip teaches the same as the step's text, so a learner can take either, and a step with no clip looks finished instead of broken. An exercise has none, because a clip there would give the answer away. |
| D32 | The lesson videos are fetched only after the learner was asked, once, on Today, with a box that is ticked beforehand. A redirect may lead to any host under `githubusercontent.com`. That the learner was asked is an empty file in the clip folder. This replaces D30's download on the first start and its one asset host; the rest of D30 stays | A download without a question; one fixed asset host; the answer as an event in the learner's event log | The learner knows who sees the request before it is made. GitHub has changed its file host before, and a fixed name would stop every older copy of Kalinka, while the checksum guards the content whatever the host is. The videos belong to the computer and not to a progress profile, so an answer in one profile's log would be asked for again in the next, and after a reset. |

## Sources

- [Spring Boot 4.1.0 available now](https://spring.io/blog/2026/06/10/spring-boot-4/)
- [Spring Boot 4.1.1 available now](https://spring.io/blog/2026/08/20/spring-boot-4-1-1-available-now/)
- [Spring news roundup, week of 19 Oct 2026 (release candidates)](https://infoq.com/news/2026/10/spring-news-roundup-oct19-2026)
- [Spring Boot versions and EOL dates](https://www.herodevs.com/blog-posts/spring-boot-versions-eol-dates-and-latest-releases-april-2026)
- [Apache Maven Wrapper 3.3.4](https://maven.apache.org/tools/wrapper/download.cgi)
- [Apache Maven 4.0.0-rc-6 release notes](https://maven.apache.org/docs/4.0.0-rc-6/release-notes.html)
- [Gradle installation: requires a JDK to run](https://docs.gradle.org/current/userguide/installation.html)
- [Gradle 8.13 release notes: daemon JVM auto-provisioning](https://docs.gradle.org/8.13/release-notes.html)
- [Spring Boot 4.1 system requirements (GraalVM 25)](https://docs.spring.io/spring-boot/4.1/system-requirements.html)
- [REST Assured home (Groovy removed from core module)](https://rest-assured.io/)
