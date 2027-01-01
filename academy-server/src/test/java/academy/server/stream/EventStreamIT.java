package academy.server.stream;

import academy.core.event.EventJson;
import academy.core.event.TestFinished;
import academy.server.Await;
import academy.server.Learner;
import academy.server.Servers;
import academy.server.SseClient;
import academy.server.SseClient.SseEvent;
import academy.server.ingest.Delivery;
import academy.server.ingest.Ingestor;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Tag;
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

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The live stream (server-api-and-sse spec, TEST-CONDITION-SSE-01 to TEST-CONDITION-SSE-05), with the production
 * heartbeat.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EventStreamIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Duration WAIT = Duration.ofSeconds(5);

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

    /**
     * TEST-CONDITION-SSE-01: a subscriber gets the ingested test.finished (id = event ID, data = the event)
     * and the item's updated progress, within 1 s of the notify (NON-FUNCTIONAL-REQUIREMENT-2).
     */
    @TestCase("TEST-CONDITION-SSE-01")
    @Test
    void subscriberGetsTestFinishedAndProgressWithinOneSecond() {
        try (SseClient client = SseClient.connect(port, null)) {
            assertThat(client.status()).isEqualTo(200);
            assertThat(client.contentType()).startsWith("text/event-stream");
            awaitSubscribers(1);
            TestFinished event = Learner.finished("rest-assured/01-first-request/exercise-1", "PASSED",
                    Learner.caught("bug-404-returns-200"),
                    Learner.escaped("bug-wrong-content-type", "Check the content type"));
            new Learner(home).append(event);

            long start = System.nanoTime();
            assertThat(Learner.notify(port, event.id())).isEqualTo(204);
            SseEvent finished = client.next(WAIT);
            SseEvent progress = client.next(WAIT);
            long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();

            assertThat(finished.name()).isEqualTo("test.finished");
            assertThat(finished.id()).isEqualTo(event.id());
            assertThat(JSON.readTree(finished.data())).isEqualTo(JSON.readTree(EventJson.write(event)));
            assertThat(progress.name()).isEqualTo("progress");
            assertThat(progress.id()).as("progress events carry no id").isNull();
            JsonNode summary = JSON.readTree(progress.data());
            assertThat(summary.get("item").stringValue()).isEqualTo("rest-assured/01-first-request/exercise-1");
            assertThat(summary.get("attempts").longValue()).isEqualTo(1);
            assertThat(summary.get("lastStatus").stringValue()).isEqualTo("PASSED");
            assertThat(summary.get("lastEventId").stringValue()).isEqualTo(event.id());
            assertThat(summary.get("lastBugs")).hasSize(2);
            assertThat(millis)
                    .as("notify to both events delivered, ms (NON-FUNCTIONAL-REQUIREMENT-2)").isLessThan(1000);
        }
    }

    /**
     * TEST-CONDITION-SSE-02: a client reconnecting with Last-Event-ID gets every missed event, each once, then
     * live events, with events being ingested while it reconnects. An unknown ID gets "resync".
     */
    @TestCase("TEST-CONDITION-SSE-02")
    @Test
    void reconnectWithLastEventIdReplaysMissedEventsWithoutDuplicates() throws Exception {
        Learner learner = new Learner(home);
        TestFinished seen;
        try (SseClient first = SseClient.connect(port, null)) {
            awaitSubscribers(1);
            seen = Learner.finished("rest-assured/02-response-bodies/exercise-1", "PASSED");
            learner.append(seen);
            Learner.notify(port, seen.id());
            assertThat(first.next(WAIT).id()).isEqualTo(seen.id());
        }
        List<TestFinished> missed = List.of(Learner.finished("rest-assured/02-response-bodies/exercise-1", "FAILED"),
                Learner.finished("rest-assured/02-response-bodies/exercise-2", "PASSED"));
        missed.forEach(learner::append);
        Learner.notify(port, missed.get(1).id());
        Await.until(WAIT, () -> ingestor.stats().offset() == fileSize(), "missed events ingested");

        List<TestFinished> during = new ArrayList<>();
        for (int number = 0; number < 20; number++) {
            during.add(Learner.finished("rest-assured/02-response-bodies/solution-1",
                    number % 2 == 0 ? "PASSED" : "FAILED"));
        }
        Thread writer = Thread.ofPlatform().start(() -> {
            for (TestFinished event : during) {
                learner.append(event);
                Learner.notify(port, event.id());
            }
        });
        List<String> expected = new ArrayList<>();
        missed.forEach(event -> expected.add(event.id()));
        during.forEach(event -> expected.add(event.id()));
        try (SseClient again = SseClient.connect(port, seen.id())) {
            writer.join();
            List<String> received = new ArrayList<>();
            for (int count = 0; count < expected.size(); count++) {
                SseEvent finished = again.next(WAIT);
                assertThat(finished.name()).isEqualTo("test.finished");
                received.add(finished.id());
                SseEvent progress = again.next(WAIT);
                assertThat(progress.name()).isEqualTo("progress");
                assertThat(JSON.readTree(progress.data()).get("lastEventId").stringValue()).isEqualTo(finished.id());
            }
            assertThat(received).as("each missed and live event once, in order").containsExactlyElementsOf(expected);
            List<String> history = ingestor.callOnIngestThread(log -> log.after(seen.id()).orElseThrow(), WAIT)
                    .stream().map(Delivery::eventId).toList();
            assertThat(received).isEqualTo(history);
            Thread.sleep(500);
            assertThat(again.received().stream().filter(event -> !event.isComment()).count())
                    .as("nothing sent twice").isEqualTo(2L * expected.size());
        }

        try (SseClient latest = SseClient.connect(port, during.getLast().id())) {
            TestFinished next = Learner.finished("rest-assured/02-response-bodies/exercise-2", "FAILED");
            learner.append(next);
            Learner.notify(port, next.id());
            assertThat(latest.next(WAIT).id()).as("nothing replayed after the latest ID").isEqualTo(next.id());
        }
        try (SseClient unknown = SseClient.connect(port, "no-such-event-id")) {
            SseEvent resync = unknown.next(WAIT);
            assertThat(resync.name()).isEqualTo("resync");
            assertThat(resync.id()).isNull();
        }
    }

    /** TEST-CONDITION-SSE-03: two subscribers both receive every event, in order. */
    @TestCase("TEST-CONDITION-SSE-03")
    @Test
    void twoSubscribersBothReceiveEveryEvent() {
        try (SseClient tab1 = SseClient.connect(port, null); SseClient tab2 = SseClient.connect(port, null)) {
            awaitSubscribers(2);
            Learner learner = new Learner(home);
            List<TestFinished> events = List.of(
                    Learner.finished("rest-assured/03-collections-and-pagination/exercise-1", "PASSED"),
                    Learner.finished("rest-assured/03-collections-and-pagination/exercise-2", "FAILED"),
                    Learner.finished("rest-assured/03-collections-and-pagination/exercise-1", "PASSED"));
            for (TestFinished event : events) {
                learner.append(event);
                Learner.notify(port, event.id());
            }
            List<String> ids = events.stream().map(TestFinished::id).toList();
            for (SseClient tab : List.of(tab1, tab2)) {
                List<String> received = new ArrayList<>();
                for (int count = 0; count < events.size(); count++) {
                    SseEvent finished = tab.next(WAIT);
                    assertThat(finished.name()).isEqualTo("test.finished");
                    received.add(finished.id());
                    assertThat(tab.next(WAIT).name()).isEqualTo("progress");
                }
                assertThat(received).containsExactlyElementsOf(ids);
            }
        }
    }

    /**
     * TEST-CONDITION-SSE-04: an idle stream stays open on heartbeat comments. This run idles 40 s, past the
     * 30 s async default; the extended run below idles the full 5 minutes.
     */
    @TestCase("TEST-CONDITION-SSE-04")
    @Test
    void idleStreamIsKeptOpenByHeartbeats() throws InterruptedException {
        assertIdleStreamStaysOpen(Duration.ofSeconds(40), 2);
    }

    /** TEST-CONDITION-SSE-04, the full condition: idle for 5 minutes (nightly, extended profile). */
    @TestCase("TEST-CONDITION-SSE-04")
    @Tag("extended")
    @Test
    void idleStreamIsKeptOpenByHeartbeatsForFiveMinutes() throws InterruptedException {
        assertIdleStreamStaysOpen(Duration.ofMinutes(5), 19);
    }

    /**
     * TEST-CONDITION-SSE-05: on shutdown, open streams end cleanly (the page then shows the stopped banner)
     * and shutdown with two streams open finishes within 5 s.
     */
    @TestCase("TEST-CONDITION-SSE-05")
    @Test
    void shutdownClosesStreamsCleanlyWithinFiveSeconds(@TempDir Path ownHome) {
        ConfigurableApplicationContext server = Servers.start(ownHome);
        int ownPort = Servers.port(server);
        EventStream ownStream = server.getBean(EventStream.class);
        try (SseClient firstTab = SseClient.connect(ownPort, null);
                SseClient secondTab = SseClient.connect(ownPort, null)) {
            Await.until(WAIT, () -> ownStream.subscribers() == 2, "two streams open");
            String page = Learner.get(ownPort, "/today");

            long start = System.nanoTime();
            server.close();
            long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();

            assertThat(millis).as("shutdown with two open streams, ms").isLessThan(5000);
            Await.until(WAIT, () -> firstTab.endedByServer() && secondTab.endedByServer(),
                    "both streams ended by the server");
            assertThat(firstTab.failure()).isNull();
            assertThat(secondTab.failure()).isNull();
            assertThat(ownStream.subscribers()).isZero();
            assertThat(page).as("the stopped banner is in the page before the server stops")
                    .contains("Kalinka has stopped. Press Start Kalinka in your IDE.");
        } finally {
            server.close();
        }
    }

    /**
     * No spec ID: after a progress.reset, a client reconnecting with a Last-Event-ID
     * from before the reset gets exactly one "resync" and none of the pre-reset events.
     */
    @Test
    void reconnectWithPreResetIdAfterResetGetsOnlyResync(@TempDir Path ownHome) throws InterruptedException {
        try (ConfigurableApplicationContext server = Servers.start(ownHome)) {
            int ownPort = Servers.port(server);
            Ingestor own = server.getBean(Ingestor.class);
            Learner learner = new Learner(ownHome);
            TestFinished first = Learner.finished("rest-assured/05-negative-and-boundary-tests/exercise-1", "PASSED");
            TestFinished second = Learner.finished("rest-assured/05-negative-and-boundary-tests/exercise-2", "FAILED");
            learner.append(first, second, Learner.reset());
            Learner.notify(ownPort, first.id());
            Await.until(WAIT, () -> own.stats().applied() == 3, "two events and the reset ingested");

            try (SseClient again = SseClient.connect(ownPort, first.id())) {
                SseEvent resync = again.next(WAIT);
                assertThat(resync.name()).isEqualTo("resync");
                Thread.sleep(500);
                assertThat(again.received().stream().filter(event -> !event.isComment()).map(SseEvent::name).toList())
                        .as("exactly one resync, no replayed pre-reset event").containsExactly("resync");
            }
        }
    }

    private void assertIdleStreamStaysOpen(Duration idle, int minPings) throws InterruptedException {
        try (SseClient client = SseClient.connect(port, null)) {
            awaitSubscribers(1);
            Thread.sleep(idle.toMillis());
            long pings = client.received().stream().filter(event -> " ping".equals(event.comment())).count();
            assertThat(pings).as("heartbeat comments in %s", idle).isGreaterThanOrEqualTo(minPings);
            assertThat(client.endedByServer()).as("still open").isFalse();
            assertThat(client.failure()).isNull();

            TestFinished event = Learner.finished("rest-assured/04-creating-resources/exercise-1", "PASSED");
            new Learner(home).append(event);
            Learner.notify(port, event.id());
            assertThat(client.next(WAIT).id()).as("still delivering after the idle time").isEqualTo(event.id());
        }
    }

    private void awaitSubscribers(int count) {
        // The emitter is registered on the ingest thread before the response headers go out, so once a client has
        // its headers it is subscribed. A closed client is only noticed on the next write, so the count can be
        // higher than the open clients, never lower.
        assertThat(streamBean.subscribers()).as("registered before the headers were sent").isGreaterThanOrEqualTo(count);
    }

    @Autowired
    EventStream streamBean;

    private long fileSize() {
        try {
            return java.nio.file.Files.size(ingestor.logFile());
        } catch (java.io.IOException _) {
            return -1;
        }
    }
}
