package academy.shelf.http;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Shelf on the JDK HTTP server, seen from a client: what reaches the Shelf, what comes back,
 * what the guard refuses, and that the server leaves no thread behind.
 */
class ShelfHttpServerTest {

    static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    final ShelfHttpServer server = ShelfHttpServer.start();

    @AfterEach
    void stop() {
        server.close();
    }

    HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return HTTP.send(request.timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString());
    }

    HttpRequest.Builder at(String target) {
        return HttpRequest.newBuilder(URI.create(server.baseUrl() + target));
    }

    int port() {
        return URI.create(server.baseUrl()).getPort();
    }

    /** One request written byte for byte, so the test chooses every header, Host included. */
    record RawAnswer(int status, List<String> headerLines, String body) {

        boolean hasHeader(String name, String value) {
            return headerLines.stream().anyMatch(line -> line.toLowerCase(Locale.ROOT)
                    .equals(name.toLowerCase(Locale.ROOT) + ": " + value.toLowerCase(Locale.ROOT)));
        }
    }

    RawAnswer sendExact(String method, String target, String... headers) throws IOException {
        try (Socket socket = new Socket("127.0.0.1", port())) {
            socket.setSoTimeout(5000);
            String head = method + " " + target + " HTTP/1.1\r\n"
                    + Arrays.stream(headers).map(header -> header + "\r\n").collect(Collectors.joining())
                    + "Content-Length: 0\r\nConnection: close\r\n\r\n";
            OutputStream out = socket.getOutputStream();
            out.write(head.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            InputStream in = socket.getInputStream();
            String answer = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            int split = answer.indexOf("\r\n\r\n");
            List<String> lines = List.of(answer.substring(0, split).split("\r\n"));
            return new RawAnswer(Integer.parseInt(lines.getFirst().split(" ")[1]), lines.subList(1, lines.size()),
                    answer.substring(split + 4));
        }
    }

    String host() {
        return "Host: 127.0.0.1:" + port();
    }

    @Nested
    class WhatTheShelfAnswers {

        @Test
        void aBookComesBackAsTheShelfWroteIt() throws Exception {
            HttpResponse<String> response = send(at("/shelf/books/1").GET());

            assertThat(response.statusCode()).as("status").isEqualTo(200);
            assertThat(response.headers().firstValue("Content-Type")).as("Content-Type").contains("application/json");
            assertThat(response.body()).as("body").isEqualTo("{\"id\":1,\"title\":\"Testing in the Dark\","
                    + "\"author\":\"Mira Ivanova\",\"isbn\":\"9780000000001\",\"price\":24.50,\"stock\":12,"
                    + "\"tags\":[\"testing\",\"craft\"]}");
        }

        @Test
        void everyAnswerOfTheShelfNamesKalinka() throws Exception {
            HttpResponse<String> response = send(at("/shelf/books/1").GET());

            assertThat(response.headers().firstValue("X-Academy-Identity")).as("identity").contains("kalinka");
        }

        @Test
        void theHeadersTheShelfSetsAreSent() throws Exception {
            HttpResponse<String> response = send(at("/shelf/books/1").POST(HttpRequest.BodyPublishers.noBody()));

            assertThat(response.statusCode()).as("status").isEqualTo(405);
            assertThat(response.headers().firstValue("Allow")).as("Allow")
                    .contains("GET,HEAD,PUT,PATCH,DELETE,OPTIONS");
        }

        @Test
        void anAnswerWithoutABodySendsNone() throws Exception {
            HttpResponse<String> response = send(at("/shelf/reset").POST(HttpRequest.BodyPublishers.noBody()));

            assertThat(response.statusCode()).as("status").isEqualTo(204);
            assertThat(response.body()).as("body").isEmpty();
        }

        @Test
        void headGetsTheHeadersWithoutTheBody() throws Exception {
            HttpResponse<String> response = send(at("/shelf/books/1").HEAD());

            assertThat(response.statusCode()).as("status").isEqualTo(200);
            assertThat(response.headers().firstValue("Content-Type")).as("Content-Type").contains("application/json");
            assertThat(response.body()).as("body").isEmpty();
        }

        @Test
        void theRequestBodyReachesTheShelf() throws Exception {
            HttpResponse<String> response = send(at("/shelf/auth/token").header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"admin\",\"password\":\"admin-pass\"}")));

            assertThat(response.statusCode()).as("status").isEqualTo(200);
            assertThat(response.body()).as("body").contains("\"role\":\"ADMIN\"");
        }

        @Test
        void theQueryReachesTheShelf() throws Exception {
            HttpResponse<String> response = send(at("/shelf/bugs?item=rest-assured/01-first-request/exercise-1")
                    .GET());

            assertThat(response.statusCode()).as("status").isEqualTo(200);
            assertThat(response.body()).as("listing").contains("\"id\":\"lesson-01-missing-500\"");
        }

        @Test
        void theBugHeaderReachesTheShelf() throws Exception {
            HttpResponse<String> response = send(at("/shelf/books/1")
                    .header("X-Academy-Bug","lesson-01-book-get-500").GET());

            assertThat(response.statusCode()).as("status under lesson-01-book-get-500").isEqualTo(500);
        }

        @Test
        void theRawPathReachesTheShelfAsSent() throws Exception {
            HttpResponse<String> response = send(at("/shelf/books/%31;x=y").GET());

            assertThat(response.statusCode()).as("status of /shelf/books/%31;x=y").isEqualTo(200);
            assertThat(response.body()).as("body").contains("\"id\":1,");
        }
    }

    @Nested
    class TheGuard {

        @Test
        void aForeignHostIsRefusedWithNoBody() throws Exception {
            RawAnswer answer = sendExact("GET", "/shelf/books/1", "Host: evil.example:" + port());

            assertThat(answer.status()).as("status").isEqualTo(403);
            assertThat(answer.body()).as("body").isEmpty();
        }

        @Test
        void aRefusalStillNamesKalinka() throws Exception {
            RawAnswer answer = sendExact("GET", "/shelf/books/1", "Host: evil.example:" + port());

            assertThat(answer.hasHeader("X-Academy-Identity", "kalinka")).as("identity in " + answer.headerLines())
                    .isTrue();
        }

        @Test
        void theGuardChecksThePortTheRequestArrivedOn() throws Exception {
            assertThat(sendExact("GET", "/shelf/books/1", "Host: localhost:" + port()).status()).as("localhost")
                    .isEqualTo(200);
            assertThat(sendExact("GET", "/shelf/books/1", "Host: localhost:" + (port() + 1)).status())
                    .as("another port").isEqualTo(403);
        }

        @Test
        void aForeignOriginIsRefused() throws Exception {
            assertThat(sendExact("POST", "/shelf/reset", host(), "Origin: http://evil.example").status()).isEqualTo(403);
        }

        @Test
        void twoOriginsAreRefused() throws Exception {
            String local = "Origin: http://127.0.0.1:" + port();

            assertThat(sendExact("GET", "/shelf/books/1", host(), local, local).status()).isEqualTo(403);
        }

        @Test
        void aStateChangeOnTheShelfNeedsNoOriginAndNoClientHeader() throws Exception {
            assertThat(sendExact("POST", "/shelf/reset", host()).status()).isEqualTo(204);
        }

        @Test
        void aStateChangeOutsideTheShelfNeedsOriginAndClientHeader() throws Exception {
            assertThat(sendExact("POST", "/shelf/../api/events/notify", host()).status())
                    .as("POST /shelf/../api/events/notify without the headers").isEqualTo(403);
            assertThat(sendExact("POST", "/api/events/notify", host(), "Origin: http://127.0.0.1:" + port(),
                    "X-Academy-Client: academy-junit").status()).as("with both headers").isEqualTo(404);
        }
    }

    @Nested
    class PathsOutsideTheShelf {

        @ParameterizedTest
        @CsvSource({"/api/progress", "/shelfx", "/", "/shelf/../index.html"})
        void areNotFound(String path) throws Exception {
            RawAnswer answer = sendExact("GET", path, host());

            assertThat(answer.status()).as("status of GET %s", path).isEqualTo(404);
            assertThat(answer.body()).as("body of GET %s", path).isEmpty();
            assertThat(answer.hasHeader("X-Academy-Identity", "kalinka")).as("identity on GET %s", path).isTrue();
        }
    }

    @Nested
    class ThePathTheGuardSees {

        @ParameterizedTest
        @CsvSource({"/shelf/books/%31;x=y, /shelf/books/1", "/shelf/../api, /api", "/shelf/./reset, /shelf/reset",
                "/../shelf, /shelf", "/shelf//reset, /shelf/reset", "/shelf/%2e%2e/api, /api", "/shelf/a+b, /shelf/a+b",
                "/shelf/, /shelf", "/, /"})
        void isDecodedAndNormalizedAsAServletContainerDoes(String raw, String seen) {
            assertThat(ShelfHttpServer.containerPath(URI.create(raw))).as("path the guard sees for %s", raw)
                    .isEqualTo(seen);
        }
    }

    @Nested
    class TheServerItself {

        @Test
        void itListensOnLoopbackOnAFreePort() {
            try (ShelfHttpServer second = ShelfHttpServer.start()) {
                assertThat(server.baseUrl()).matches("http://127\\.0\\.0\\.1:\\d+");
                assertThat(second.baseUrl()).as("a second server").isNotEqualTo(server.baseUrl());
            }
        }

        @Test
        void itsThreadsNeverKeepTheJvmAlive() throws Exception {
            send(at("/shelf/books/1").GET());

            assertThat(serverThreads()).as("threads of the in-process Shelf").isNotEmpty()
                    .allSatisfy(thread -> assertThat(thread.isDaemon()).as(thread.getName() + " is a daemon").isTrue());
        }

        @Test
        void closeStopsListening() {
            server.close();

            assertThatThrownBy(() -> send(at("/shelf/books/1").GET())).isInstanceOf(ConnectException.class);
        }

        @Test
        void closeEndsEveryThreadItStarted() throws Exception {
            send(at("/shelf/books/1").GET());

            server.close();

            for (Thread thread : serverThreads()) {
                thread.join(Duration.ofSeconds(5));
            }
            assertThat(serverThreads()).as("threads left after close").isEmpty();
        }

        List<Thread> serverThreads() {
            return Thread.getAllStackTraces().keySet().stream()
                    .filter(thread -> thread.getName().equals("HTTP-Dispatcher"))
                    .filter(Thread::isAlive)
                    .toList();
        }
    }
}
