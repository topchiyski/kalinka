# Course: API bugs, caught with REST Assured

> **Course** · [Shelf API](shelf/shelf-api.md) · [Lesson 01](lessons/01-first-request.md) · [Planted-bug catalog](authoring/planted-bug-catalog.md)

*Version 1.0.0 · last reviewed 2026-12-03 · first course of the API path · 8 lessons, 19 graded items, 62 planted bugs*

Eight kinds of bug that real APIs ship, one small bookshop service that runs on your machine, and tests graded by the bugs they catch. You will write API tests in Java with JUnit and REST Assured against **Shelf**. Every exercise is graded the same way: your test must pass against the bug-free Shelf **and fail against every copy of Shelf with a planted bug**. A green test that lets bugs through counts for nothing here, because it counts for nothing at work either.

## How to take this course

1. Start Kalinka: `./academy` (`.\academy.cmd` on Windows). Open the repository in IntelliJ.
2. Open [lesson 01](lessons/01-first-request.md) in the IDE's markdown preview.
3. Each lesson is one kind of bug. It opens with a real incident, then gives the theory, runnable examples and a bad and good example you can run. Before the exercise you write down where you think the bugs hide. After it you get a red test that someone else wrote, and you find out why it is red. A solution is there to open after you have tried.
4. Click the green arrow next to an exercise. The result shows per bug: caught, or escaped (your test let it through) with a hint.

Everything also works without the browser: the IDE test tree shows the same verdicts (caught, escaped or errored for each bug).

Your tests also run when Kalinka is not started. Then the test run starts its own copy of Shelf and prints one line that says so. Your results are saved, and the browser shows them when you start `./academy`.

## 1. Assumptions

| Item | Value | Source |
|---|---|---|
| Topic as scoped | Functional testing of web APIs that use HTTP (Hypertext Transfer Protocol) and JSON (JavaScript Object Notation), with REST Assured and JUnit, from first request to a feature-level test set | Product scope |
| Learner | Can write and run a JUnit test in IntelliJ and read basic Java (records, lambdas, streams). No REST Assured or HTTP testing experience needed | Target audience: Java-literate automation engineers and developers moving toward SDET (software development engineer in test) |
| Hours per week | 8 (default) | `ASSUMPTION:` adjust the calendar column below to your own rhythm |
| Goal of this course | Competent (level 2 of the API path): test a small API unaided from a written specification, and know why each assertion (the check that fails when the answer is wrong) is there | |
| Tooling | Java 25, Maven wrapper, IntelliJ IDEA (free tier), JUnit Jupiter API, REST Assured, Hamcrest, REST Assured JSON schema validator | [Technical design](../../docs/design/technical-design.md) |
| In scope | Requests, status codes, bodies, collections, pagination, create, update, delete, validation and boundaries, authentication and authorization, specifications, schemas, a feature test set | |
| Out of scope for this course | UI (user interface) testing, performance, deep security testing, contract testing between teams, mocking, CI (continuous integration) design, non-Java stacks | Product scope. What comes after this course is in the [public roadmap](../../docs/roadmap.md) |

**Versions.** The stack is JUnit (Jupiter, version managed by Spring Boot 4). The current JUnit line is 6.x (6.0 shipped 30 Sep 2025; 6.1 on 19 May 2026); the lesson code uses only the Jupiter API (`org.junit.jupiter.*`), which is the same in JUnit 5 and 6. REST Assured 6.x is current. Exact versions are pinned in the build, not in the lessons.

## 2. Roadmap

| Level | Module | Lessons | Hours | Weeks at 8 h | Exit capability |
|---|---|---|---|---|---|
| Level 1 Novice | Module 1 Reading responses | [01](lessons/01-first-request.md), [02](lessons/02-response-bodies.md), [03](lessons/03-collections-and-pagination.md) | 7.25 | 0.9 | Write guided tests for single objects and lists, and explain what each assertion rules out |
| Level 2 Competent | Module 2 Changing data, access and suites | [04](lessons/04-creating-resources.md), [05](lessons/05-negative-and-boundary-tests.md), [06](lessons/06-updates-deletes-and-isolation.md), [07](lessons/07-authentication-and-authorization.md), [08](lessons/08-maintainable-suites-and-final-project.md) + final project | 18.25 | 2.3 | Test a feature unaided from its specification: calculations, state, access |
| **Total** | 2 modules | **8 lessons** | **25.5** | **about 3** | |

Hours per lesson:

| Lesson | Study | Practice | Project | Total |
|---|---|---|---|---|
| 01 The status code that lies | 0.5 | 1.5 | | 2.0 |
| 02 Right shape, wrong data | 0.75 | 1.75 | | 2.5 |
| 03 Lists that lose, repeat or miscount | 0.75 | 2.0 | | 2.75 |
| 04 Saved, or only said so | 0.75 | 2.0 | | 2.75 |
| 05 Wrong at the edge of a rule | 1.0 | 2.0 | | 3.0 |
| 06 Changed too much, too little, or the wrong thing | 0.75 | 2.0 | | 2.75 |
| 07 The wrong person got in | 0.75 | 2.0 | | 2.75 |
| 08 The contract that drifted, and the final project | 1.0 | 2.0 | 4.0 | 7.0 |
| **Sum** | **6.25** | **15.25** | **4.0** | **25.5** |

Each lesson and each item in it has a key in words, for example `rest-assured/03-collections-and-pagination/exercise-1`. The key comes from the lesson's file name, so it stays the same if lessons move between modules.

## 3. Concept map

Each arrow means "is needed by". The order of the lessons is a valid reading of this graph that gets you writing graded tests in the first hour.

```mermaid
flowchart TD
  Lesson01["01 Request, status code, oracle"] --> Lesson02["02 Body fields, matchers, BigDecimal"]
  Lesson02 --> Lesson03["03 Lists, query params, pagination"]
  Lesson02 --> Lesson04["04 POST, Location, read-after-write"]
  Lesson04 --> Lesson05["05 Partitions, boundaries, parameterized tests"]
  Lesson04 --> Lesson06["06 PATCH, DELETE, isolation"]
  Lesson05 --> Lesson06
  Lesson05 --> Lesson07["07 Tokens, 401 vs 403, authorization matrix"]
  Lesson06 --> Lesson07
  Lesson03 --> Lesson08["08 Specs, schemas, final project: Orders"]
  Lesson06 --> Lesson08
  Lesson07 --> Lesson08
```

The thread through every lesson is one question: **which broken system would still pass this test?** Lesson 01 asks it about a status code, lesson 08 about a whole feature.

## Readiness check

Two checks, so the course adapts to where you start.

**Before the course (level 0, not taught here).** If you cannot do all five, spend a few hours on the prerequisite first; the lessons assume them.

| # | Task | Pass standard | If you fail |
|---|---|---|---|
| 1 | Write a JUnit test with `@Test` that asserts `2 + 2 == 4`, and run it from IntelliJ | Green in under 5 minutes | Search "JUnit user guide writing tests" (docs.junit.org) |
| 2 | Write a Java record `Point(int x, int y)` and compare two instances with `equals` | Explain why the result is `true` | Search "dev.java records tutorial" |
| 3 | Name the four HTTP methods used to read, create, partly update and delete | `GET`, `POST`, `PATCH`, `DELETE` | Search "MDN HTTP overview" |
| 4 | Say what the first digit of a status code means for 2xx, 4xx, 5xx | Success, client error, server error | Same as 3 |
| 5 | Clone this repository and start `./academy` | Browser shows Today, with your next exercise | [Technical design, setup](../../docs/design/technical-design.md) |

**Inside the course (skip lessons you already know).** Try a lesson's exercise **before** reading the lesson. If your test is green on the bug-free Shelf and catches every named bug, move on. That is what the [completion rules](#completion-rules) ask of each exercise. The six exercises below cover the course; passing all six suggests you are ready for the [final project](lessons/08-maintainable-suites-and-final-project.md#final-project-orders-exercises-2-to-4), which is open at any time.

| # | Exercise | Covers lessons |
|---|---|---|
| 1 | [Lesson 02, exercise](lessons/02-response-bodies.md#exercise) exact values of a book | 01, 02 |
| 2 | [Lesson 03, exercise](lessons/03-collections-and-pagination.md#exercise) last page with size 7 | 03 |
| 3 | [Lesson 05, exercise](lessons/05-negative-and-boundary-tests.md#exercise) title length rule | 04, 05 |
| 4 | [Lesson 06, exercise](lessons/06-updates-deletes-and-isolation.md#exercise) patch stock to zero, then tags | 06 |
| 5 | [Lesson 07, exercise](lessons/07-authentication-and-authorization.md#exercise) authorization matrix | 07 |
| 6 | [Lesson 08, exercise 1](lessons/08-maintainable-suites-and-final-project.md#exercise-1) page schema | 08 |

## 4. Lessons

| # | Lesson | You will use | Graded items | Named bugs | Hidden |
|---|---|---|---|---|---|
| 01 | [The status code that lies](lessons/01-first-request.md) | a first request, status codes, content types | bad and good example, exercise | 5 | 1 |
| 02 | [Right shape, wrong data](lessons/02-response-bodies.md) | JSON paths, matchers, exact decimals | bad and good example, exercise | 5 | 1 |
| 03 | [Lists that lose, repeat or miscount](lessons/03-collections-and-pagination.md) | query parameters, collection matchers, pagination | bad and good example, exercise | 5 | 1 |
| 04 | [Saved, or only said so](lessons/04-creating-resources.md) | POST with a record as the body, the `Location` header, read-after-write | bad and good example, exercise | 5 | 1 |
| 05 | [Wrong at the edge of a rule](lessons/05-negative-and-boundary-tests.md) | partitions and boundaries, parameterized tests | bad and good example, exercise | 5 | 1 |
| 06 | [Changed too much, too little, or the wrong thing](lessons/06-updates-deletes-and-isolation.md) | PATCH and DELETE, data the test creates itself | bad and good example, exercise | 6 | 1 |
| 07 | [The wrong person got in](lessons/07-authentication-and-authorization.md) | tokens, 401 and 403, an authorization matrix | bad and good example, exercise | 5 | 1 |
| 08 | [The contract that drifted](lessons/08-maintainable-suites-and-final-project.md) | request and response specifications, JSON schemas | bad and good example, exercise 1 | 5 | 1 |
| 08 | [Final project: Orders](lessons/08-maintainable-suites-and-final-project.md#final-project-orders-exercises-2-to-4) | everything above | exercises 2 to 4 | 0 | 13 |
| | **Course** | | **19** | **41** | **21** |

Every lesson also has a prediction before its exercise and a red test to diagnose after it. Neither counts toward completion. Every lesson follows the same structure, checked by lint rules LESSON-RULE-01 to LESSON-RULE-17 in the [content test spec](../../docs/testing/test-design/content-and-lessons.md#lesson-contract-checks).

## The final project

The course ends with the Orders feature and no help. Three areas: pricing, stock and access. Four bugs each in pricing and access, five in stock. No names and no hints: after a run you see how many you caught, and nothing else.

1. Read the [Orders specification](shelf/shelf-api.md#orders). It is the only source of truth.
2. Write a table of test cases for each area before any code: the rule, the input, the expected result.
3. Write the tests. No hard-coded generated IDs; every request goes through a spec.
4. When a count is short, go back to the specification and look for the rule that no test of yours covers.

The [solution](solutions/08-maintainable-suites-and-final-project.md#final-project-orders) is always open. It ends with the list of the thirteen bugs and where each one comes from.

## Completion rules

| Outcome | Standard |
|---|---|
| **Course complete** | Every pair and exercise of lessons 01 to 08 green on the bug-free Shelf with every named bug caught, and at least 6 of the 13 final project bugs caught |
| **Mastery** | Course complete, plus at least 10 of the 13 final project bugs with at least 3 in each area, and at least 6 of the 8 lesson hidden bugs |

A hidden bug has no name and no hint. It measures whether you tested the rule or the hints. If you miss the hidden bug of a lesson, repeat that lesson. These numbers are a first setting, and missing a hidden bug never stops you from moving on.

## 5. Retention schedule

Retrieval beats rereading: rebuild from memory, then check against the grader. These are suggestions for a weekly rhythm of your own; nothing nags you if you skip one.

| When | What | Lesson IDs |
|---|---|---|
| 1 day after a lesson | Answer its self-check without looking | the lesson you finished |
| 1 week after a lesson | Delete your exercise body and rebuild it from an empty method; run it against the planted bugs | the exercise of lessons 01 to 07, one per week |
| 1 month after the course | Rebuild the three exercises with the most transferable patterns | the exercises of lessons 03 (pagination), 05 (boundaries) and 06 (partial update) |
| 3 months after the course | Rebuild the final project from an empty class, tables of test cases first | lesson 08, exercises 2 to 4 |

## 6. Proof of skill

| Evidence | What it shows | How |
|---|---|---|
| Skill card | Your claims, one per lesson, each with the bugs behind it: how many you caught, out of how many, and whether the unnamed one was among them. It is practice evidence from your own machine, not a certificate | Planned for the results page: "Share skill card" (opt-in). Not built yet |
| Your final project test class | That you can design a feature test set from a specification | Publish it in your own repository with the tables of test cases |
| A short write-up | That you can explain testing decisions | "Three bugs my green tests missed": one escaped bug per lesson you struggled with, and the assertion that caught it |

The claims of the course, one per lesson:

- **01.** I can write an API test that tells the right answer from a wrong status code.
- **02.** I can assert values and types in a JSON response, so a field with the right name but wrong content fails my test.
- **03.** I can test a paged list so that a missing, extra or miscounted item fails my test.
- **04.** I can read a created resource back from its Location header and catch a field that was not stored as sent.
- **05.** I can turn a length or range rule into partition and boundary cases.
- **06.** I can test a partial update for what changed and what did not change.
- **07.** I can turn an access rule into a matrix of callers and status codes, and tell "not signed in" from "not allowed".
- **08.** I can pin a response's shape with a JSON schema, so a missing field, a wrong type or one broken list item fails my test.

There is no REST Assured certification. A public repository with tests that catch planted bugs is stronger evidence than one would be.

## 7. What this course cannot give you

- **Unclear specifications.** Shelf has a complete specification. Real APIs rarely do, and deciding what the right answer *is* (the oracle problem) is most of the job. Practice by writing a specification for an undocumented endpoint at work and getting it reviewed by its developer.
- **Unstable environments.** Shelf answers in milliseconds and never goes down. Shared test environments time out, change under you and hold other people's data. Only real projects teach you to tell a flaky test (one that passes and fails on the same code) from a flaky environment.
- **Arguing about a bug.** The grader decides here. At work you convince a developer and a product owner. Practice: file one well-evidenced bug report per week on any project, including open source.
- **Scale and production.** Suites of thousands of tests, parallel runs, data management, monitoring. Those are later courses on the path, and they need real exposure to stick.

## Further reading

- ISTQB (International Software Testing Qualifications Board) Certified Tester Foundation Level (CTFL v4.0, syllabus v4.0.1, checked on istqb.org on 2026-12-13): shared vocabulary for partitions, boundaries and oracles. [istqb.org](https://istqb.org/certifications/certified-tester-foundation-level-ctfl-v4-0/)
- ISTQB Advanced Level Test Automation Engineering (CTAL-TAE v2.0, checked on istqb.org on 2026-12-13): automation architecture beyond one course. [istqb.org](https://istqb.org/certifications/certified-tester-advanced-level-test-automation-engineering-ctal-tae-v2-0/)

ISTQB® is a registered trademark of the International Software Testing Qualifications Board. Kalinka is not affiliated with or endorsed by ISTQB.

## For authors

- [Planted-bug catalog](authoring/planted-bug-catalog.md): every planted bug, its hint, and which item it grades.
- Platform requirements: what the lessons need from the grading engine (ENGINE-REQUIREMENT-1 to ENGINE-REQUIREMENT-18), listed as FUNCTIONAL-REQUIREMENT-11 to FUNCTIONAL-REQUIREMENT-22 and FUNCTIONAL-REQUIREMENT-41 to FUNCTIONAL-REQUIREMENT-46 in the [technical design](../../docs/design/technical-design.md#3-requirements).
- Lesson files follow the front-matter format of [lesson 01](lessons/01-first-request.md); reference solutions live in [`src/solutions`](src/solutions) and compile only in the `solutions` and `content` profiles. `./mvnw -B -Psolutions -pl courses/api-rest-assured -am verify` compiles every lesson's reference solution and runs lesson 01's against its planted bugs; `./mvnw -B -Pcontent verify` runs every lesson's reference solution against every planted bug.
- Definition of done for a lesson: [quality gates](../../docs/testing/quality-gates.md#definition-of-done).
