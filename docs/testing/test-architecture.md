# Test architecture

> [Testing hub](README.md) · [Strategy](test-strategy.md) · [Risks](risk-register.md) · [Traceability](traceability-matrix.md) · [Quality gates](quality-gates.md) · **Architecture**

*Version 1.0.0 · last reviewed 2026-12-30*

## Where tests live

```
kalinka/
├── academy-core/src/test/java/...        unit (*Test), property-based (*Properties), integration (*IT)
├── academy-junit/src/test/java/...       unit, component (JUnit Platform Launcher), integration
├── academy-shelf/src/test/java/...       unit, architecture rules
├── academy-server/src/test/java/...      unit, Spring slice, integration (*IT), security guard tests
├── academy-testkit/                      shared test support, test scope only:
│   ├── src/main/java/.../TestCase.java       @TestCase("TEST-CONDITION-LOG-03") annotation
│   ├── src/main/java/.../EventBuilder.java   fluent builders for events
│   ├── src/main/java/.../SchemaAssert.java   JSON Schema assertions
│   ├── src/main/resources/fixtures/          golden event logs (see test data)
│   └── src/test/java/.../DocsConsistencyTest.java
├── contracts/event-v1.schema.json        shared by Java and TypeScript tests
├── courses/api-rest-assured/
│   └── src/test/java/...                 lesson tests (learner-facing) + content checks (*Proof IT, profile "content")
├── academy-server/src/main/resources/templates/   page templates; their page tests (*PageTest) in academy-server/src/test/java/
├── browser-tests/                        Playwright Test with TypeScript, Chromium
│   └── tests/*.spec.ts                   browser checks of today's pages; journeys, accessibility, visual regression later
└── .github/workflows/
    ├── ci.yml  nightly.yml  codeql.yml  scorecard.yml  release.yml
```

## Naming and test condition IDs

| Kind | Suffix | Runner | Example |
|---|---|---|---|
| Unit or component | `*Test` | Maven Surefire | `AcademyHomeResolverTest` |
| Property-based | `*Properties` | Surefire (jqwik engine) | `EventLogReaderProperties` |
| Integration | `*IT` | Maven Failsafe | `ConcurrentAppendIT` |
| Content proof | `*ProofIT` | Surefire, `content` profile | `PlantedBugProofIT` |
| Page | `*PageTest` | Maven Surefire | `ResultsPageTest` |
| End to end | `*.spec.ts` | Playwright Test | `j01-first-green.spec.ts` |

Every automated test carries the ID of the test condition it implements, so a red CI run names the spec and the risk directly:

- Java: `@TestCase("TEST-CONDITION-LOG-03")` from `academy-testkit`, which also sets the display name prefix.
- TypeScript: the ID starts the test title, for example `test('JOURNEY-02 escaped bug shows hint', ...)`.

`DocsConsistencyTest` checks both directions between IDs in specs and IDs in code ([traceability rules](traceability-matrix.md#how-this-matrix-is-verified)).

## Tools

| Purpose | Tool | Notes |
|---|---|---|
| Test framework | JUnit (Jupiter and Platform, version managed by Spring Boot 4) | The product itself is built on the Platform API |
| Assertions | AssertJ | Readable failure messages matter in a teaching product |
| Property-based testing | jqwik | Runs on the JUnit Platform |
| Spring testing | Spring Boot Test (slices and `@SpringBootTest`) | |
| HTTP and SSE clients in tests | `java.net.http.HttpClient` | No extra dependency; SSE read line by line |
| JSON Schema validation (Java) | networknt `json-schema-validator` | `UNVERIFIED:` choose the version that supports the schema draft used in `contracts/` |
| Architecture rules | ArchUnit | |
| Mutation testing | PIT (`pitest-maven` + JUnit Jupiter plugin) | [Mutation gate](quality-gates.md#mutation-gate) |
| Page tests | Spring MVC page tests with AssertJ | The page logic and words, in Java ([TEST-DECISION-12](decisions.md#test-decision-12-page-logic-and-words-are-tested-in-java)) |
| End to end | Playwright Test with TypeScript (Chromium; Firefox and WebKit later) | In `browser-tests/` ([TEST-DECISION-10](decisions.md#test-decision-10-browser-tests-use-playwright-test-with-typescript)) |
| Accessibility | Manual checks. Planned: axe (`@axe-core/playwright`) | [Accessibility spec](non-functional/accessibility.md) |
| Visual regression | Planned: Playwright Test screenshot assertions | Linux runner only, to avoid font-rendering noise |
| Link checking | lychee | [Documentation gate](quality-gates.md#documentation-gate) |
| Static security analysis | GitHub CodeQL (Java and TypeScript), Dependabot | [Security spec](non-functional/security.md) |

Version numbers are pinned in the build files, not in this document, and follow the [version policy D9](../design/technical-design.md).

## Architecture rules

ArchUnit tests in each module, and one test that reads the Shelf module's pom (TEST-CONDITION-ARCHITECTURE-15), make the design's boundaries executable. A rule that matches no class fails, so a rule cannot go stale without being noticed, and each rule has a fixture that breaks it.

| ID | Module | Condition | Expected | Automated in |
|---|---|---|---|---|
| TEST-CONDITION-ARCHITECTURE-01 | core | Production classes | No class depends on a class in `org.springframework..` | `CoreBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-02 | core | Production classes outside the log package | No class writes, creates or deletes a file | `CoreBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-03 | junit | Production classes | No class depends on a class in `academy.server..` or `academy.shelf..` | `JunitBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-04 | junit | Production classes | No class writes, creates or deletes a file | `JunitBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-05 | server, shelf | Controllers in the server; every production class in the Shelf | No such class touches the file system | `ServerBoundariesTest`, `ShelfBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-06 | shelf | Production classes | No class depends on a class in `academy.server..`, `academy.core..`, `academy.junit..`, `org.springframework..`, `jakarta..` or `org.apache..` | `ShelfBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-07 | server, shelf | Production classes | No class writes, creates or deletes a file, with one exception in the server: `ClipFetcher` puts checked lesson videos into the clip folder | `ServerBoundariesTest`, `ShelfBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-08 | core | Production classes | Every dependency is in the JDK, in Jackson or in `academy.core..` | `CoreBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-09 | junit | Classes that are not a target of the grading package | No class selects or clears the current bug | `JunitBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-10 | server | Production classes | No class depends on the registry of planted bugs in `academy.shelf.bug..` | `ServerBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-11 | junit | Classes other than the grading rules | No class names a verdict constant | `JunitBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-12 | junit | Classes other than the server address | No class reads a system property or the environment | `JunitBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-13 | junit | Public types outside the `spi` package | Each one is on the list in the test | `JunitBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-14 | every module | Production classes | No class is named `*Helper`, `*Manager`, `*Processor`, `*Util`, `*Utils` or `*Impl` | each `*BoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-15 | shelf | The module's pom | No dependency on `academy-server`, a web framework or a servlet container | `ShelfDependenciesTest` |
| TEST-CONDITION-ARCHITECTURE-16 | server, shelf | Classes that hand a request to the Shelf's handler (its HTTP adapters: the server's filter and the JDK HTTP server in `academy.shelf.http`) | No class depends on the registry of planted bugs in `academy.shelf.bug..` | `ServerBoundariesTest`, `ShelfBoundariesTest` |
| TEST-CONDITION-ARCHITECTURE-17 | every module | Production classes | No class calls Java's reflection (a member of `java.lang.reflect`, a method handle lookup, or a reflective member of `Class` such as `forName` or `getMethod`) or depends on a `java.lang.reflect` type, unless the class and what it uses are on the exception list, `academy-testkit/src/test/resources/code-rules/reflection-exceptions.txt`, each with its reason and a review date. JUnit's own support classes do the reflection the engine needs. | each `*BoundariesTest`, `TestkitBoundariesTest` |

## Two example tests

Property-based check of the tolerant reader ([TEST-CONDITION-LOG-09](test-design/event-log-and-home.md#format-and-tolerant-reader)): for any mix of valid events and garbage lines, the reader returns exactly the valid events, in order, and never throws.

```java
class EventLogReaderProperties {

    @Property
    @TestCase("TEST-CONDITION-LOG-09")
    void readerKeepsExactlyTheValidLines(@ForAll("mixedLogs") List<LogLine> lines) throws IOException {
        Path home = Files.createTempDirectory("academy-el09-");
        try {
            Files.write(home.resolve("events.jsonl"), lines.stream().map(LogLine::text).toList());

            List<Event> read = new EventLogReader(home).readAll();

            assertThat(read).extracting(Event::id)
                .containsExactlyElementsOf(lines.stream().filter(LogLine::valid).map(LogLine::id).toList());
        } finally {
            deleteTree(home);
        }
    }
}
```

jqwik 1.10.2 does not inject JUnit's `@TempDir` into property methods (found in a spike), so each try creates and deletes its own temporary folder. The `mixedLogs` provider and `deleteTree` are defined in the same class; the real test is `EventLogReaderProperties`.

Decision table for verdicts ([TEST-CONDITION-GRADER-01 to TEST-CONDITION-GRADER-06](test-design/grading-engine.md#verdict-decision-table)), one test per row, on the grading rules alone. Two of the rows:

```java
class GradingVerdictTest {

    static final PlantedBug VISIBLE = new PlantedBug("bug-visible", false, Optional.of("Check the status code"));

    static Grade underABug(Throwable thrown) {
        return GradingRules.grade(VISIBLE, Outcome.PASSED, GradingRules.classify(Optional.of(thrown)), Optional.of(thrown));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-01")
    void anAssertionErrorUnderABugIsACatch() {
        Grade grade = underABug(new AssertionFailedError("expected: <404> but was: <200>"));

        assertThat(grade.verdict()).isEqualTo(Verdict.CAUGHT);
        assertThat(grade.caught()).as("the grade counts as caught").isTrue();
        assertThat(grade.visibleHint()).as("a caught bug shows no hint").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-04")
    void aCrashUnderABugIsNotACatch() {
        Grade grade = underABug(new NullPointerException("in test code"));

        assertThat(grade.verdict()).isEqualTo(Verdict.ERRORED);
        assertThat(grade.errored()).as("the grade counts as errored").isTrue();
        assertThat(grade.caught()).as("the grade counts as caught").isFalse();
        assertThat(grade.visibleHint()).isEmpty();
    }
}
```

## Documentation checks

`DocsConsistencyTest` lives in `academy-testkit` and reads the repository as data:

1. Collects every ID defined in `docs/testing/**` (pattern `TEST-CONDITION-[A-Z]+-\d{2}`, `PERFORMANCE-`, `SECURITY-`, `ACCESSIBILITY-`, `COMPATIBILITY-`, `CHARTER-`, `JOURNEY-`), expanding ranges such as "TEST-CONDITION-GRADER-01 to TEST-CONDITION-GRADER-07".
2. Collects every ID used in `@TestCase` annotations and Playwright titles.
3. Applies the four [traceability rules](traceability-matrix.md#how-this-matrix-is-verified).
4. Checks each testing document has a `Version ... last reviewed` line.

## Frontend

Kalinka's pages are built on the server from templates, so the page templates and their page tests need only Java. Today the folder checks the server state texts and the live update of Today in a real browser; the journeys come with the pages they need. Kalinka's own browser tests, in `browser-tests/`, need Node, the latest LTS release, for the maintainer and for contributors who change the pages; learners never need Node. Their supply chain: a lockfile, `npm ci`, pinned versions, install scripts off and Dependabot for npm ([TEST-DECISION-10](decisions.md#test-decision-10-browser-tests-use-playwright-test-with-typescript)). Details: [frontend spec](test-design/frontend.md).

## Test environments

| Environment | Used for | Notes |
|---|---|---|
| Developer machine | All PR-gate checks | Tests always use `@TempDir` homes; they never touch a real profile |
| GitHub Actions, Ubuntu | PR gate, visual regression | |
| GitHub Actions, Ubuntu, macOS, Windows | Main gate, setup matrix, latency | Temurin JDK 25 |
| Machines of people who run the course cold | Acceptance | [Session sheets](reports/sessions/README.md) |
