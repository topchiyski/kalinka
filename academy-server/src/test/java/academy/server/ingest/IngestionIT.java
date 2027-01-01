package academy.server.ingest;

import academy.core.event.TestFinished;
import academy.server.Await;
import academy.server.Learner;
import academy.server.Servers;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ingestion of the event log (server-api-and-sse spec, TEST-CONDITION-API-01 to TEST-CONDITION-API-05). Events are
 * written with academy-core's EventLog and notified with the request academy-junit sends.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IngestionIT {

    static final String GOLDEN = "/fixtures/logs/v1-golden-1000.jsonl";
    static final String GOLDEN_EXPECTED = "/fixtures/logs/v1-golden-1000.expected.json";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    Ingestor ingestor;

    /** TEST-CONDITION-API-01: after a notify, only the 3 new lines are read, from the stored offset. */
    @TestCase("TEST-CONDITION-API-01")
    @Test
    void notifyReadsOnlyTheNewLinesFromTheStoredOffset() throws IOException {
        Learner learner = new Learner(home);
        TestFinished[] old = {Learner.finished("rest-assured/01-first-request/example-1", "PASSED"),
                Learner.finished("rest-assured/01-first-request/example-1", "PASSED"),
                Learner.finished("rest-assured/01-first-request/bad-and-good-example-1", "PASSED")};
        learner.append(old);
        Learner.notify(port, old[2].id());
        awaitLastEvent("rest-assured/01-first-request/bad-and-good-example-1", old[2].id());
        IngestStats before = statsBetweenRuns();
        assertThat(before.offset()).isEqualTo(Files.size(ingestor.logFile()));

        TestFinished[] fresh = {Learner.finished("rest-assured/01-first-request/exercise-1", "PASSED"),
                Learner.finished("rest-assured/01-first-request/exercise-1", "FAILED"),
                Learner.finished("rest-assured/01-first-request/solution-1", "PASSED")};
        learner.append(fresh);
        assertThat(Learner.notify(port, fresh[2].id())).isEqualTo(204);
        awaitLastEvent("rest-assured/01-first-request/solution-1", fresh[2].id());

        IngestStats after = statsBetweenRuns();
        assertThat(after.linesRead() - before.linesRead()).as("lines read after the notify").isEqualTo(3);
        assertThat(after.applied() - before.applied()).as("events applied").isEqualTo(3);
        assertThat(after.offset()).as("stored offset is the end of the log").isEqualTo(Files.size(ingestor.logFile()));
        assertThat(item("rest-assured/01-first-request/exercise-1").get("attempts").longValue()).isEqualTo(2);
        assertThat(item("rest-assured/01-first-request/exercise-1").get("lastEventId").stringValue())
                .isEqualTo(fresh[1].id());
        assertThat(item("rest-assured/01-first-request/example-1").get("attempts").longValue())
                .as("old lines not read again").isEqualTo(2);
    }

    /**
     * TEST-CONDITION-API-02: the same event, in the log twice, reached by notify and then by the poll, is ingested
     * once.
     */
    @TestCase("TEST-CONDITION-API-02")
    @Test
    void sameEventFromNotifyAndPollIsIngestedOnce() throws Exception {
        Learner learner = new Learner(home);
        TestFinished event = Learner.finished("rest-assured/02-response-bodies/exercise-1", "PASSED");
        IngestStats before = statsBetweenRuns();
        learner.append(event);
        assertThat(Learner.notify(port, event.id())).isEqualTo(204);
        awaitLastEvent("rest-assured/02-response-bodies/exercise-1", event.id());

        learner.append(event);
        long logSize = Files.size(ingestor.logFile());
        Await.until(Duration.ofSeconds(5), () -> ingestor.stats().offset() == logSize,
                "the poll read the second copy of the line");

        IngestStats after = ingestor.stats();
        assertThat(after.linesRead() - before.linesRead()).as("both copies were read").isEqualTo(2);
        assertThat(after.applied() - before.applied()).as("ingested once").isEqualTo(1);
        assertThat(after.duplicates() - before.duplicates()).as("duplicate skipped by event ID").isEqualTo(1);
        assertThat(item("rest-assured/02-response-bodies/exercise-1").get("attempts").longValue()).isEqualTo(1);
    }

    /**
     * TEST-CONDITION-API-03: with no notify, the poll makes the event visible by 2.5 s (nothing is asserted at 1.5 s).
     */
    @TestCase("TEST-CONDITION-API-03")
    @Test
    void lostNotifyIsCoveredByThePollWithin2500Ms() {
        Learner learner = new Learner(home);
        TestFinished event = Learner.finished("rest-assured/03-collections-and-pagination/exercise-1", "PASSED");
        learner.append(event);
        long millis = Await.until(Duration.ofMillis(2500),
                () -> lastEventIdOf("rest-assured/03-collections-and-pagination/exercise-1").equals(event.id()),
                "event visible through the poll");
        assertThat(millis).isLessThanOrEqualTo(2500);
    }

    /**
     * TEST-CONDITION-API-04: a server started, and restarted, on the committed golden log of 1,000 events
     * rebuilds a read model equal to the golden expected model, before it answers any request.
     */
    @TestCase("TEST-CONDITION-API-04")
    @Test
    void restartOnTheGoldenLogRebuildsTheExpectedModel(@TempDir Path goldenHome) throws IOException {
        try (InputStream golden = Objects.requireNonNull(IngestionIT.class.getResourceAsStream(GOLDEN))) {
            Files.copy(golden, goldenHome.resolve("events.jsonl"));
        }
        JsonNode expected;
        try (InputStream in = Objects.requireNonNull(IngestionIT.class.getResourceAsStream(GOLDEN_EXPECTED))) {
            expected = JSON.readTree(in);
        }
        List<JsonNode> answers = new ArrayList<>();
        for (int start = 1; start <= 2; start++) {
            try (ConfigurableApplicationContext server = Servers.start(goldenHome)) {
                JsonNode progress = JSON.readTree(Learner.get(Servers.port(server), "/api/progress"));
                assertThat(progress.get("devProfile").stringValue()).isEqualTo(goldenHome.toString());
                assertThat(versionZeroFields(progress)).as("v0 fields of the read model after start %d", start)
                        .isEqualTo(expected);
                answers.add(progress);
                IngestStats stats = server.getBean(Ingestor.class).stats();
                assertThat(stats.applied()).as("events applied").isEqualTo(1000);
                assertThat(stats.duplicates()).isZero();
                assertThat(stats.linesRead()).as("1,000 events plus the header line").isEqualTo(1001);
            }
        }
        assertThat(answers.get(1)).as("the whole answer after the restart").isEqualTo(answers.get(0));
    }

    private static JsonNode versionZeroFields(JsonNode progress) {
        // The golden expected model holds the answer as v0 gave it; v1 only adds fields, so those are taken off.
        ObjectNode versionZero = JSON.createObjectNode();
        ArrayNode items = versionZero.putArray("items");
        for (JsonNode item : progress.get("items")) {
            ObjectNode itemFields = ((ObjectNode) item).deepCopy();
            itemFields.remove("complete");
            itemFields.remove("firstAttempt");
            items.add(itemFields);
        }
        versionZero.set("counts", progress.get("counts"));
        return versionZero;
    }

    /** TEST-CONDITION-API-05: events appended while the server is down are all ingested on the next start, in order. */
    @TestCase("TEST-CONDITION-API-05")
    @Test
    void eventsAppendedWhileDownAreIngestedOnNextStartInOrder(@TempDir Path downHome) {
        Learner learner = new Learner(downHome);
        TestFinished first = Learner.finished("rest-assured/05-negative-and-boundary-tests/exercise-1", "PASSED");
        try (ConfigurableApplicationContext server = Servers.start(downHome)) {
            learner.append(first);
            Learner.notify(Servers.port(server), first.id());
            Ingestor running = server.getBean(Ingestor.class);
            Await.until(Duration.ofSeconds(5), () -> running.stats().applied() == 1, "first event ingested");
        }

        List<TestFinished> whileDown = List.of(
                Learner.finished("rest-assured/05-negative-and-boundary-tests/exercise-1", "FAILED"),
                Learner.finished("rest-assured/05-negative-and-boundary-tests/exercise-2", "PASSED"),
                Learner.finished("rest-assured/05-negative-and-boundary-tests/exercise-1", "PASSED"),
                Learner.finished("rest-assured/05-negative-and-boundary-tests/solution-1", "PASSED"),
                Learner.finished("rest-assured/05-negative-and-boundary-tests/exercise-2", "FAILED"));
        whileDown.forEach(learner::append);

        try (ConfigurableApplicationContext server = Servers.start(downHome)) {
            Ingestor restarted = server.getBean(Ingestor.class);
            assertThat(restarted.stats().applied()).as("all ingested before the first request").isEqualTo(6);
            List<String> order = restarted.callOnIngestThread(history -> history.after(first.id()).orElseThrow(),
                    Duration.ofSeconds(5)).stream().map(Delivery::eventId).toList();
            assertThat(order).as("in log order").containsExactlyElementsOf(
                    whileDown.stream().map(TestFinished::id).toList());
            JsonNode progress = JSON.readTree(Learner.get(Servers.port(server), "/api/progress"));
            assertThat(progress.get("counts").get("events").longValue()).isEqualTo(6);
            assertThat(findItem(progress, "rest-assured/05-negative-and-boundary-tests/exercise-1")
                    .get("attempts").longValue()).isEqualTo(3);
            assertThat(findItem(progress, "rest-assured/05-negative-and-boundary-tests/exercise-1")
                    .get("lastEventId").stringValue())
                    .isEqualTo(whileDown.get(2).id());
            assertThat(findItem(progress, "rest-assured/05-negative-and-boundary-tests/exercise-2")
                    .get("lastStatus").stringValue()).isEqualTo("FAILED");
        }
    }

    /**
     * No spec ID yet (a progress reset rotates the file): a log that becomes shorter than
     * the stored offset is read again from the start, and open streams get "resync".
     */
    @Test
    void shorterLogIsReadAgainFromTheStart(@TempDir Path rotatedHome) throws IOException {
        Learner learner = new Learner(rotatedHome);
        List<TestFinished> before = List.of(
                Learner.finished("rest-assured/06-updates-deletes-and-isolation/exercise-1", "PASSED"),
                Learner.finished("rest-assured/06-updates-deletes-and-isolation/exercise-1", "PASSED"),
                Learner.finished("rest-assured/06-updates-deletes-and-isolation/exercise-2", "PASSED"));
        try (ConfigurableApplicationContext server = Servers.start(rotatedHome)) {
            Ingestor rotating = server.getBean(Ingestor.class);
            before.forEach(learner::append);
            Learner.notify(Servers.port(server), before.getLast().id());
            Await.until(Duration.ofSeconds(5), () -> rotating.stats().applied() == 3, "three events ingested");

            try (academy.server.SseClient client = academy.server.SseClient.connect(Servers.port(server), null)) {
                TestFinished after = Learner.finished("rest-assured/06-updates-deletes-and-isolation/solution-1",
                        "FAILED");
                Path log = rotating.logFile();
                Files.writeString(log, academy.core.event.EventJson.write(after) + "\n");
                Learner.notify(Servers.port(server), after.id());
                Await.until(Duration.ofSeconds(5), () -> rotating.stats().rebuilds() == 1, "log read again from 0");

                assertThat(client.next(Duration.ofSeconds(5)).name()).isEqualTo("resync");
                assertThat(rotating.progress().counts().events()).isEqualTo(1);
                assertThat(rotating.progress().items()).singleElement()
                        .satisfies(summary -> assertThat(summary.lastEventId()).isEqualTo(after.id()));
                assertThat(rotating.stats().offset()).isEqualTo(Files.size(log));
            }
        }
    }

    // The counts between two runs: a page shows an event before its run ends, the counts change at the end.
    private IngestStats statsBetweenRuns() {
        return ingestor.callOnIngestThread(_ -> ingestor.stats(), Duration.ofSeconds(5));
    }

    private void awaitLastEvent(String item, String eventId) {
        Await.until(Duration.ofSeconds(5), () -> lastEventIdOf(item).equals(eventId), item + " has event " + eventId);
    }

    private String lastEventIdOf(String item) {
        return ingestor.progress().items().stream().filter(summary -> summary.item().equals(item))
                .map(summary -> summary.lastEventId()).findFirst().orElse("");
    }

    private JsonNode item(String item) {
        return findItem(JSON.readTree(Learner.get(port, "/api/progress")), item);
    }

    private static JsonNode findItem(JsonNode progress, String item) {
        for (JsonNode node : progress.get("items")) {
            if (node.get("item").stringValue().equals(item)) {
                return node;
            }
        }
        throw new AssertionError("no item " + item + " in " + progress);
    }
}
