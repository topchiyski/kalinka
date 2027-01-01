package academy.core.log;

import academy.core.event.Event;
import academy.core.event.EventJson;
import academy.core.event.Events;
import academy.core.event.LessonViewed;
import academy.core.event.PlanSet;
import academy.core.event.ProgressReset;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.core.redact.Redactor;
import academy.testkit.SchemaAssert;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** TEST-CONDITION-LOG-01: every type round-trips through EventLog and EventLogReader and matches the contract. */
class EventRoundTripTest {

    @TempDir
    Path home;

    final List<String> warnings = new ArrayList<>();

    EventLog log() {
        return new EventLog(home, Duration.ofSeconds(2), warnings::add, new Redactor("/home/nobody-here"));
    }

    /** Every type; plan.set with each field and with none, progress.reset with an archive and without. */
    static List<Event> events() {
        List<Event> all = new ArrayList<>(Events.oneOfEachType());
        all.add(Events.failedWithError("expected status 200 but was 404"));
        all.add(caughtWith("status of GET /answer ==> expected: <404> but was: <200>", false));
        all.add(Events.weeklyPlan());
        all.add(Events.clearedPlan());
        all.add(Events.resetWithArchive("events-2026-12-05T17-10-02.123Z.jsonl"));
        all.add(Events.resetWithArchive("events-2026-12-05T17-10-02.123Z-2.jsonl"));
        return all;
    }

    @Test
    void aPlanWithARepeatedOrUnknownDayOrABadTimeDoesNotMatchTheSchema() {
        String plan = EventJson.write(Events.weeklyPlan());

        SchemaAssert.assertValidEvent(plan);
        SchemaAssert.assertInvalidEvent(plan.replace("\"THURSDAY\"", "\"TUESDAY\""));
        SchemaAssert.assertInvalidEvent(plan.replace("\"THURSDAY\"", "\"THURSDAYS\""));
        SchemaAssert.assertInvalidEvent(plan.replace("\"08:30\"", "\"8:30\""));
        SchemaAssert.assertInvalidEvent(plan.replace("\"08:30\"", "\"24:00\""));
    }

    @Test
    void aResetWhoseArchiveIsNotAnArchiveNameDoesNotMatchTheSchema() {
        String reset = EventJson.write(Events.resetWithArchive("events-2026-12-05T17-10-02.123Z.jsonl"));

        SchemaAssert.assertValidEvent(reset);
        SchemaAssert.assertInvalidEvent(reset.replace("events-2026-12-05T17-10-02.123Z.jsonl", "../outside/x.jsonl"));
        SchemaAssert.assertInvalidEvent(reset.replace("events-2026-12-05T17-10-02.123Z.jsonl", "archive/events.jsonl"));
    }

    static TestFinished caughtWith(String failure, boolean hidden) {
        return new TestFinished(Events.envelope("ide"), "rest-assured/01-first-request/exercise-1", "PASSED", 7,
                List.of(new BugResult("bug-answers-200", Verdict.CAUGHT, hidden, null, failure)), null);
    }

    @Test
    void aFailureMessageLongerThanTheRedactedLimitDoesNotMatchTheSchema() {
        String limit = "x".repeat(Redactor.MAX_LENGTH) + Redactor.TRUNCATION_MARKER;

        SchemaAssert.assertValidEvent(EventJson.write(caughtWith(limit, false)));
        SchemaAssert.assertInvalidEvent(EventJson.write(caughtWith(limit + "x", false)));
    }

    @Test
    void aHiddenBugWithAFailureMessageDoesNotMatchTheSchema() {
        String hidden = EventJson.write(caughtWith(null, true));

        SchemaAssert.assertValidEvent(hidden);
        SchemaAssert.assertInvalidEvent(
                hidden.replace("\"hidden\":true}", "\"hidden\":true,\"failure\":\"a message\"}"));
    }

    @ParameterizedTest
    @MethodSource("events")
    @TestCase("TEST-CONDITION-LOG-01")
    void everyFieldIsEqualAfterWriteAndReadAndTheLineMatchesTheSchema(Event event) throws IOException {
        assertThat(log().append(event)).isEqualTo(AppendResult.WRITTEN);

        List<Event> read = new EventLogReader(home, warnings::add).readAll();

        assertThat(read).containsExactly(event);
        List<String> lines = Files.readAllLines(home.resolve("events.jsonl"));
        assertThat(lines).hasSize(1);
        SchemaAssert.assertValidEvent(lines.getFirst());
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-01")
    void allFourTypesRoundTripInOneFileInOrder() throws IOException {
        List<Event> events = Events.oneOfEachType();
        events.forEach(event -> assertThat(log().append(event)).isEqualTo(AppendResult.WRITTEN));

        assertThat(new EventLogReader(home, warnings::add).readAll()).containsExactlyElementsOf(events);
        Files.readAllLines(home.resolve("events.jsonl")).forEach(SchemaAssert::assertValidEvent);
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-01")
    void theGoldenFixtureReadsAsAllFourTypes() throws IOException {
        copyFixture("v1-all-types.jsonl");

        ReadResult parsed = new EventLogReader(home, warnings::add).readFrom(0);

        assertThat(parsed.events()).extracting(Event::type).containsExactly(
                TestFinished.TYPE, TestFinished.TYPE, LessonViewed.TYPE, PlanSet.TYPE, ProgressReset.TYPE);
        TestFinished first = (TestFinished) parsed.events().getFirst();
        assertThat(first.id()).isEqualTo("0f0e5a1c-7b1d-4c55-9a51-1f3c2a000001");
        assertThat(first.envelope().ts()).isEqualTo(Instant.parse("2026-11-16T10:15:02.123Z"));
        assertThat(first.envelope().source()).isEqualTo("ide");
        assertThat(first.envelope().session()).isEqualTo("fixture-session-1");
        assertThat(first.item()).isEqualTo("rest-assured/03-collections-and-pagination/exercise-2");
        assertThat(first.status()).isEqualTo("PASSED");
        assertThat(first.durationMs()).isEqualTo(412);
        assertThat(first.bugs())
                .extracting(bug -> bug.id() + " " + bug.verdict() + " " + bug.hidden() + " "
                        + bug.hint())
                .containsExactly("bug-pagination-off-by-one CAUGHT false null",
                        "bug-404-returns-200 ESCAPED false Check the status code on unknown IDs",
                        "bug-hidden-1 ERRORED true null");
        assertThat(first.error()).isNull();
        TestFinished second = (TestFinished) parsed.events().get(1);
        assertThat(second.error().message()).isEqualTo("expected status 200 but was 404 in ~/kalinka/Test.java");
        assertThat(second.bugs()).isEmpty();
        assertThat(((LessonViewed) parsed.events().get(2)).item())
                .isEqualTo("rest-assured/03-collections-and-pagination/theory-1");
        assertThat(parsed.unknownTypeLines()).as("the fixture header").isEqualTo(1);
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-LOG-01")
    void eachFixtureLineIsWrittenBackByteForByte() throws IOException {
        copyFixture("v1-all-types.jsonl");
        List<String> lines = Files.readAllLines(home.resolve("events.jsonl"));

        List<Event> read = new EventLogReader(home, warnings::add).readAll();

        assertThat(read.stream().map(EventJson::write).toList())
                .containsExactlyElementsOf(lines.subList(1, lines.size()));
        assertThat(read.stream()
                .map(event -> event instanceof TestFinished finished ? finished.bugs().size() : -1).toList())
                .containsExactly(3, 0, -1, -1, -1);
        assertThat(((TestFinished) read.getFirst()).bugs().get(2).verdict()).isEqualTo(Verdict.ERRORED);
    }

    void copyFixture(String name) throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/fixtures/logs/" + name)) {
            assertThat(in).as("fixture %s from academy-testkit", name).isNotNull();
            Files.write(home.resolve("events.jsonl"), in.readAllBytes());
        }
    }
}
