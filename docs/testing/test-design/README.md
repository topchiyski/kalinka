# Test design specifications

> [Testing hub](../README.md) · [Strategy](../test-strategy.md) · [Risks](../risk-register.md) · [Traceability](../traceability-matrix.md) · **Test design index**

*Version 1.0.0 · last reviewed 2026-12-18*

Each spec lists the **test conditions** for one area, the **technique** used to derive them, and where they are automated. Test conditions are the stable unit of traceability: tests may be rewritten, IDs don't change.

## Specs

| Spec | Area | Main techniques | Risks |
|---|---|---|---|
| [Event log and academy home](event-log-and-home.md) | `academy-core`, isolation guard | Decision table, equivalence partitioning, boundary value analysis, property-based | [RISK-03](../risk-register.md#register), [RISK-05](../risk-register.md#register), [RISK-10](../risk-register.md#register), [RISK-13](../risk-register.md#register) |
| [Grading engine](grading-engine.md) | `academy-junit`, Shelf planted bugs | Decision table, cause-effect, differential testing | [RISK-01](../risk-register.md#register), [RISK-14](../risk-register.md#register) |
| [Server API and live stream](server-api-and-sse.md) | `academy-server` | State transition, equivalence partitioning, boundary values | [RISK-05](../risk-register.md#register), [RISK-07](../risk-register.md#register), [RISK-08](../risk-register.md#register) |
| [Frontend](frontend.md) | Server-built pages and browser journeys | State transition, decision table, equivalence partitioning, boundary values, error guessing, use-case journeys | [RISK-01](../risk-register.md#register), [RISK-11](../risk-register.md#register), [RISK-12](../risk-register.md#register), [RISK-18](../risk-register.md#register), [RISK-19](../risk-register.md#register), [RISK-21](../risk-register.md#register) |
| [Content and lessons](content-and-lessons.md) | Course lessons and exercises | Checklist-based, oracle-based proofs | [RISK-02](../risk-register.md#register), [RISK-08](../risk-register.md#register) |
| [Logging and diagnostics](logging-and-diagnostics.md) | The server's log file and the lines at its boundaries | Equivalence partitioning, boundary values, error guessing | [RISK-13](../risk-register.md#register) |
| [Screen contract](screen-contract.md) | What the server reports to each page, and the jobs it does for the pages | Equivalence partitioning, state transition, decision table, boundary values, checklist-based, error guessing | [RISK-01](../risk-register.md#register), [RISK-04](../risk-register.md#register), [RISK-07](../risk-register.md#register), [RISK-11](../risk-register.md#register), [RISK-12](../risk-register.md#register), [RISK-17](../risk-register.md#register), [RISK-18](../risk-register.md#register), [RISK-19](../risk-register.md#register), [RISK-20](../risk-register.md#register), [RISK-21](../risk-register.md#register) |

Non-functional conditions live in [performance](../non-functional/performance.md), [security](../non-functional/security.md), [accessibility](../non-functional/accessibility.md) and [compatibility](../non-functional/compatibility.md). Human-judgment testing lives in the [exploratory charters](../exploratory/charters.md).

## ID scheme

| Prefix | Area |
|---|---|
| `TEST-CONDITION-HOME` | Academy home resolution |
| `TEST-CONDITION-ISOLATION` | Isolation guard |
| `TEST-CONDITION-LOG` | Event log |
| `TEST-CONDITION-GRADER` | Grading engine |
| `TEST-CONDITION-SHELF` | The Shelf and its bugs |
| `TEST-CONDITION-API` | Server ingestion, progress, reset |
| `TEST-CONDITION-SSE` | Live stream |
| `TEST-CONDITION-FRONTEND` | Pages of the version 1 screens |
| `JOURNEY` | End-to-end journeys |
| `TEST-CONDITION-CONTENT` | Content and lessons |
| `TEST-CONDITION-DIAGNOSTICS` | Logging and diagnostics |
| `TEST-CONDITION-CONTRACT` | The screen contract: each screen's facts and states |
| `TEST-CONDITION-JOBS` | The jobs the server does for the pages |
| `TEST-CONDITION-ARCHITECTURE` | Architecture rules ([test architecture](../test-architecture.md#architecture-rules)) |
| `PERFORMANCE`, `SECURITY`, `ACCESSIBILITY`, `COMPATIBILITY` | Performance, security, accessibility, compatibility |
| `CHARTER` | Exploratory charters |

IDs are never reused. A retired condition stays in its table, struck through, with the reason.

## Techniques (ISTQB CTFL, CTAL-TA)

| Technique | When we use it |
|---|---|
| Equivalence partitioning | Inputs with classes that behave alike (event types, request origins) |
| Boundary value analysis | Numeric or size limits (500-character truncation, 2-second poll, week boundaries) |
| Decision table | Rules with combined conditions (home resolution order, verdict rules) |
| State transition | Lifecycles (progress: empty, active, reset, archived) |
| Property-based | Invariants over large input spaces (reader tolerance, redaction) |
| Differential testing | Two independent views of one fact must agree (IDE tree vs results page; external vs in-process Shelf) |
| Checklist-based | Lesson contract, accessibility manual checks |
| Error guessing | The mistakes a screen most likely makes (a verdict by color only, a stale result shown as live, a missing copy line) |
| Exploratory (session-based) | First-hour experience, grader abuse, ethics |
