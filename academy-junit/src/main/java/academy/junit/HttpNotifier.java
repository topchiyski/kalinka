package academy.junit;

import academy.junit.spi.ServerUrl;
import academy.junit.spi.ShelfAddress;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Tells the Kalinka server that a new event is in the log, without blocking the test.
 * It sends an asynchronous {@code POST /api/events/notify} with the two headers FUNCTIONAL-REQUIREMENT-23 requires; an
 * unreachable server or a non-loopback URL gives one warning and never fails a test, and the log still records every
 * result.
 */
final class HttpNotifier implements Notifier {

    private static final String PATH = "/api/events/notify";
    private static final String CLIENT_HEADER = "X-Academy-Client";
    private static final String CLIENT = "academy-junit";
    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(300);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(1);

    private final Supplier<Optional<String>> server;
    private final Consumer<String> warnings;
    private final AtomicBoolean warnedUnreachable = new AtomicBoolean();
    private final AtomicBoolean warnedInvalid = new AtomicBoolean();
    private final Set<CompletableFuture<?>> inFlight = ConcurrentHashMap.newKeySet();
    private volatile HttpClient client;

    /** A notifier that asks {@code server} for the address before each hint; empty sends nothing. */
    HttpNotifier(Supplier<Optional<String>> server, Consumer<String> warnings) {
        this.server = Objects.requireNonNull(server, "server");
        this.warnings = Objects.requireNonNull(warnings, "warnings");
    }

    /** For the lesson tests of this JVM: the address they use, when a server is there to tell. */
    static HttpNotifier forThisJvm(Consumer<String> warnings) {
        return new HttpNotifier(ShelfAddress::serverToTell, warnings);
    }

    @Override
    public void notify(String eventId) {
        server.get().ifPresent(address -> notifyAt(address, eventId));
    }

    private void notifyAt(String address, String eventId) {
        ServerUrl url;
        try {
            url = ServerUrl.parse(address);
        } catch (IllegalArgumentException _) {
            if (warnedInvalid.compareAndSet(false, true)) {
                warnings.accept("Kalinka: " + ServerUrl.PROPERTY + " is \"" + address + "\", which is not a"
                        + " loopback URL (localhost or 127.0.0.1). Results are saved, but the server is"
                        + " not told about them.");
            }
            return;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(url.base() + PATH))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header(CLIENT_HEADER, CLIENT)
                .header("Origin", url.origin())
                .POST(HttpRequest.BodyPublishers.ofString("{\"id\":\"" + eventId + "\"}"))
                .build();
        CompletableFuture<HttpResponse<Void>> sent =
                client().sendAsync(request, HttpResponse.BodyHandlers.discarding());
        inFlight.add(sent);
        sent.whenComplete((response, failure) -> {
            inFlight.remove(sent);
            if (failure != null && warnedUnreachable.compareAndSet(false, true)) {
                warnings.accept("Kalinka server not reachable at " + url.base()
                        + "; results are saved and will show when it starts.");
            }
        });
    }

    @Override
    public void awaitInFlight(Duration max) {
        CompletableFuture<?>[] pending = inFlight.toArray(CompletableFuture<?>[]::new);
        if (pending.length == 0) {
            return;
        }
        try {
            CompletableFuture.allOf(pending).get(max.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException | ExecutionException _) { // a slow or failed hint is fine: the log keeps the result
        }
    }

    private HttpClient client() {
        HttpClient shared = client;
        if (shared == null) {
            synchronized (this) {
                shared = client;
                if (shared == null) {
                    shared = HttpClient.newBuilder()
                            .version(HttpClient.Version.HTTP_1_1)
                            .connectTimeout(CONNECT_TIMEOUT)
                            .build();
                    client = shared;
                }
            }
        }
        return shared;
    }
}
