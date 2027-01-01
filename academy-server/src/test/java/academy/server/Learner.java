package academy.server;

import academy.core.event.Envelope;
import academy.core.event.ErrorInfo;
import academy.core.event.Event;
import academy.core.event.ProgressReset;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.core.log.AppendResult;
import academy.core.log.EventLog;
import academy.core.redact.Redactor;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * What a learner's test JVM does, for server tests: append events with academy-core's
 * {@link EventLog} and notify the server over HTTP with exactly the request academy-junit's
 * HttpNotifier sends.
 */
public final class Learner {

    private static final AtomicLong CLOCK = new AtomicLong(Instant.parse("2026-11-17T10:00:00Z").toEpochMilli());
    private static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(2)).build();

    private final EventLog log;

    public Learner(Path home) {
        this.log = new EventLog(home, EventLog.DEFAULT_LOCK_BUDGET, _ -> {
        }, Redactor.forCurrentUser());
    }

    /** A test.finished for {@code item} with a new ID and a later timestamp than the previous one. */
    public static TestFinished finished(String item, String status, BugResult... bugs) {
        Envelope envelope = new Envelope(Event.VERSION, Event.newId(), Instant.ofEpochMilli(CLOCK.addAndGet(1000)),
                "ide", "test-session");
        ErrorInfo error = status.equals("PASSED") ? null : new ErrorInfo("expected <200> but was <404>");
        return new TestFinished(envelope, item, status, 412, List.of(bugs), error);
    }

    /** A progress.reset with a new ID and a later timestamp than the previous event. */
    public static ProgressReset reset() {
        return new ProgressReset(new Envelope(Event.VERSION, Event.newId(), Instant.ofEpochMilli(CLOCK.addAndGet(1000)),
                "ide", "test-session"));
    }

    public static BugResult caught(String id) {
        return new BugResult(id, Verdict.CAUGHT, false, null, null);
    }

    public static BugResult escaped(String id, String hint) {
        return new BugResult(id, Verdict.ESCAPED, false, hint, null);
    }

    public void append(Event... events) {
        for (Event event : events) {
            AppendResult appended = log.append(event);
            if (appended != AppendResult.WRITTEN) {
                throw new IllegalStateException("append failed: " + appended);
            }
        }
    }

    /** POST /api/events/notify as HttpNotifier sends it; returns the status. */
    public static int notify(int port, String eventId) {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/events/notify"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header("X-Academy-Client", "academy-junit")
                .header("Origin", "http://localhost:" + port)
                .POST(HttpRequest.BodyPublishers.ofString("{\"id\":\"" + eventId + "\"}"))
                .build();
        try {
            return HTTP.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    /** POST {@code body} as JSON to {@code path} with the headers the page sends; returns the answer, any status. */
    public static HttpResponse<String> post(int port, String path, String body) {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("X-Academy-Client", "academy-page")
                .header("Origin", "http://localhost:" + port)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    /** GET {@code path} on the server; returns the body (status must be 200). */
    public static String get(int port, String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(5)).GET().build();
        try {
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("GET " + path + " answered " + response.statusCode());
            }
            return response.body();
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }
}
