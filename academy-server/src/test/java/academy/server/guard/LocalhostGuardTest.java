package academy.server.guard;

import academy.core.event.TestFinished;
import academy.server.Await;
import academy.server.Learner;
import academy.server.RawHttp;
import academy.server.ingest.Ingestor;
import academy.server.progress.ProgressView;
import academy.server.stream.EventStream;
import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The localhost guard over real HTTP (security spec SECURITY-02 to SECURITY-05). Requests go through a raw
 * socket so Host and Origin are exactly what a hostile page or a DNS-rebinding attack sends.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LocalhostGuardTest {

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

    @Autowired
    EventStream stream;

    RawHttp http;

    @BeforeEach
    void client() {
        http = new RawHttp(port);
    }

    /** SECURITY-02: a foreign Host, or one that only starts or ends like a local one, gets 403 and no body. */
    @TestCase("SECURITY-02")
    @Test
    void foreignHostIsRefusedWithNoBody() throws IOException {
        List<String> hosts = List.of("evil.example:" + port, "127.0.0.1.evil.example",
                "127.0.0.1.evil.example:" + port, "localhost.evil.example:" + port, "evil.localhost:" + port,
                "localhost", "127.0.0.1", "[::1]:" + port, "localhost:" + (port == 65535 ? 1 : port + 1));
        // Not valid Host syntax: Tomcat answers 400 before any filter runs. Still refused, never served.
        List<String> malformed = List.of("localhost:" + port + ".evil.example", "127.0.0.1:" + port + "@evil.example");
        for (String path : List.of("/api/progress", "/shelf/books/1", "/results", "/", "/actuator/health")) {
            for (String host : hosts) {
                RawHttp.Response response = http.sendExact("GET", path, null, "Host: " + host);
                assertRefused(response, "GET " + path + " Host " + host);
            }
            for (String host : malformed) {
                RawHttp.Response response = http.sendExact("GET", path, null, "Host: " + host);
                assertThat(response.status()).as("GET %s Host %s", path, host).isIn(400, 403);
                assertThat(response.bodyText()).as("GET %s Host %s", path, host)
                        .doesNotContain("\"items\"", "Testing in the Dark", "Kalinka is running", "\"status\"");
            }
            for (String host : List.of("localhost:" + port, "127.0.0.1:" + port)) {
                assertThat(http.sendExact("GET", path, null, "Host: " + host).status())
                        .as("control: GET %s Host %s", path, host).isEqualTo(200);
            }
        }
    }

    /**
     * SECURITY-03: POST, PUT, PATCH and DELETE with a foreign Origin, without Origin, or without
     * X-Academy-Client get 403, and nothing changes in the event log or the read model.
     */
    @TestCase("SECURITY-03")
    @Test
    void stateChangingRequestWithoutOriginOrClientHeaderIsRefused() throws IOException {
        Learner learner = new Learner(home);
        TestFinished seeded = Learner.finished("rest-assured/01-first-request/exercise-1", "PASSED");
        learner.append(seeded);
        assertThat(Learner.notify(port, seeded.id())).isEqualTo(204);
        awaitApplied(seeded.id());
        byte[] logBefore = Files.readAllBytes(ingestor.logFile());
        List<Path> homeBefore = filesIn(home);
        ProgressView progressBefore = ingestor.progress();
        // The read model shows the event before its run ends, and stats change only at the end of the run.
        // A read queued on the ingest thread waits for that end.
        long appliedBefore = ingestor.callOnIngestThread(history -> ingestor.stats().applied(), Duration.ofSeconds(5));

        String local = "Origin: http://localhost:" + port;
        String client = "X-Academy-Client: academy-junit";
        List<List<String>> badHeaders = List.of(
                List.of("Origin: http://evil.example", client),
                List.of("Origin: http://localhost:" + port + ".evil.example", client),
                List.of(local),
                List.of(local, "X-Academy-Client: "),
                List.of(client),
                List.of("Content-Type: application/x-www-form-urlencoded"),
                List.of("Content-Type: text/plain", "Origin: http://evil.example"));
        for (String method : List.of("POST", "PUT", "PATCH", "DELETE")) {
            for (String path : List.of("/api/events/notify", "/api/progress/reset", "/api/progress/undo-reset",
                    "/api/plan")) {
                for (List<String> headers : badHeaders) {
                    List<String> all = new ArrayList<>(headers);
                    all.addFirst("Host: localhost:" + port);
                    RawHttp.Response response = http.sendExact(method, path, "{\"id\":\"forged\"}",
                            all.toArray(String[]::new));
                    assertRefused(response, method + " " + path + " " + headers);
                }
            }
        }
        // The /shelf exemption follows the normalized path, not the raw request path.
        RawHttp.Response shelfReset = http.sendExact("POST", "/shelf/reset", null, "Host: localhost:" + port);
        assertThat(shelfReset.status()).as("POST /shelf/reset without Origin or X-Academy-Client").isEqualTo(204);
        RawHttp.Response dotDot = http.sendExact("POST", "/shelf/../api/events/notify", "{\"id\":\"forged\"}",
                "Host: localhost:" + port, "Content-Type: application/json");
        assertRefused(dotDot, "POST /shelf/../api/events/notify without the headers");

        assertThat(Files.readAllBytes(ingestor.logFile())).as("event log").isEqualTo(logBefore);
        assertThat(filesIn(home)).as("files in the academy home, no archive among them").isEqualTo(homeBefore);
        assertThat(ingestor.progress()).as("read model").isEqualTo(progressBefore);
        assertThat(ingestor.stats().applied()).as("applied events").isEqualTo(appliedBefore);

        RawHttp.Response control = http.sendExact("POST", "/api/events/notify", "{\"id\":\"x\"}",
                "Host: localhost:" + port, local, client, "Content-Type: application/json");
        assertThat(control.status()).as("control: the request academy-junit sends").isEqualTo(204);
    }

    /** SECURITY-04: a preflight from a foreign origin is refused and never gets Access-Control-Allow-* headers. */
    @TestCase("SECURITY-04")
    @Test
    void foreignPreflightIsRefusedWithoutCorsHeaders() throws IOException {
        for (String path : List.of("/api/events/notify", "/api/progress/reset", "/api/progress/undo-reset", "/api/plan",
                "/api/progress", "/shelf/auth/token", "/shelf/books/1")) {
            for (String origin : List.of("http://evil.example", "http://localhost:" + port + ".evil.example", "null")) {
                RawHttp.Response response = http.send("OPTIONS", path, "Origin: " + origin,
                        "Access-Control-Request-Method: POST",
                        "Access-Control-Request-Headers: x-academy-client, content-type");
                assertRefused(response, "OPTIONS " + path + " from " + origin);
                assertThat(response.hasHeaderStartingWith("Access-Control-Allow-"))
                        .as("CORS headers on OPTIONS %s from %s", path, origin).isFalse();
            }
            RawHttp.Response local = http.send("OPTIONS", path, "Origin: http://localhost:" + port,
                    "Access-Control-Request-Method: POST");
            assertThat(local.hasHeaderStartingWith("Access-Control-Allow-"))
                    .as("the server never sends CORS headers, even to its own origin").isFalse();
        }
    }

    /** SECURITY-05: the stream and the progress API with a foreign Host get 403, and no stream is opened. */
    @TestCase("SECURITY-05")
    @Test
    void foreignHostCannotOpenTheStreamOrReadProgress() throws IOException {
        int subscribersBefore = stream.subscribers();
        for (String host : List.of("evil.example:" + port, "127.0.0.1.evil.example", "localhost.evil.example:" + port)) {
            RawHttp.Response streamResponse = http.sendExact("GET", "/api/stream", null, "Host: " + host,
                    "Accept: text/event-stream");
            assertRefused(streamResponse, "GET /api/stream Host " + host);
            assertThat(streamResponse.header("Content-Type")).as("not an event stream").isNull();
            assertThat(stream.subscribers()).as("no stream opened").isEqualTo(subscribersBefore);

            RawHttp.Response progress = http.sendExact("GET", "/api/progress", null, "Host: " + host);
            assertRefused(progress, "GET /api/progress Host " + host);
        }
    }

    private static void assertRefused(RawHttp.Response response, String what) {
        assertThat(response.status()).as("status of %s", what).isEqualTo(403);
        assertThat(response.body()).as("body of %s", what).isEmpty();
        assertThat(response.header("Content-Length")).as("Content-Length of %s", what).isEqualTo("0");
    }

    private static List<Path> filesIn(Path folder) throws IOException {
        try (Stream<Path> paths = Files.walk(folder)) {
            return paths.sorted().toList();
        }
    }

    private void awaitApplied(String eventId) {
        Await.until(Duration.ofSeconds(5),
                () -> ingestor.progress().items().stream().anyMatch(summary -> summary.lastEventId().equals(eventId)),
                "event " + eventId + " ingested");
    }
}
