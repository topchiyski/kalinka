package academy.junit;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A JDK HttpServer on 127.0.0.1 standing in for the Kalinka server in academy-junit's tests.
 * POST /shelf/auth/token answers a numbered token, /api/events/notify answers 204, /shelf/echo echoes
 * the body, GET /shelf/bugs answers the listing set for the item ({@code []} by default),
 * POST /shelf/reset answers 204 (or the status set), /shelf/answer answers the status set for the
 * selected bug (404 by default), everything else answers 200 with {}. Every request is recorded.
 * It names no server unless told to ({@link #identifyAs}).
 */
public final class StubServer implements AutoCloseable {

    /** One recorded request; header names are lower case, the query is decoded and may be empty. */
    public record Request(String method, String path, String query, Map<String, String> headers, String body) {

        public Optional<String> header(String name) {
            return Optional.ofNullable(headers.get(name.toLowerCase(Locale.ROOT)));
        }

        public Optional<String> bug() {
            return header("X-Academy-Bug");
        }
    }

    /** A canned answer: status, content type and body. */
    public record Answer(int status, String contentType, String body) {
    }

    private final HttpServer server;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private final AtomicInteger tokens = new AtomicInteger();
    private final Map<String, String> listings = new ConcurrentHashMap<>();
    private final Map<String, Integer> answers = new ConcurrentHashMap<>();
    private volatile long expiresIn = 3600;
    private volatile Optional<String> identity = Optional.empty();
    private volatile Answer listingOverride;
    private volatile boolean everyResetFails;
    private volatile int failingReset;
    private final AtomicInteger resets = new AtomicInteger();

    private StubServer(HttpServer server) {
        this.server = server;
    }

    public static StubServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            StubServer stub = new StubServer(server);
            server.createContext("/", stub::handle);
            server.setExecutor(Executors.newCachedThreadPool(task -> {
                Thread thread = new Thread(task, "stub-server");
                thread.setDaemon(true);
                return thread;
            }));
            server.start();
            return stub;
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** A port on 127.0.0.1 that nothing listens on (a closed server socket). */
    public static int closedPort() {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** Every answer carries {@code X-Academy-Identity: <identity>}, as the Kalinka server's do. */
    public void identifyAs(String name) {
        this.identity = Optional.of(name);
    }

    public void expiresIn(long seconds) {
        this.expiresIn = seconds;
    }

    /** The JSON array GET /shelf/bugs?item={@code item} answers. */
    public void listing(String item, String bugs) {
        listings.put(item, bugs);
    }

    /** Every GET /shelf/bugs answers this instead, whatever the item. */
    public void listingAnswers(Answer answer) {
        this.listingOverride = answer;
    }

    /** Every POST /shelf/reset answers 500. */
    public void failEveryReset() {
        this.everyResetFails = true;
    }

    /** The POST /shelf/reset with this number, counted from 1, answers 503; the others answer 204. */
    public void failReset(int number) {
        this.failingReset = number;
    }

    /** The status /shelf/answer gives under the selected bug; {@code ""} is the bug-free Shelf. */
    public void answer(String bug, int status) {
        answers.put(bug, status);
    }

    public List<Request> requests() {
        return List.copyOf(requests);
    }

    public List<Request> requestsTo(String path) {
        return requests.stream().filter(request -> request.path().equals(path)).toList();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body;
        try (InputStream in = exchange.getRequestBody()) {
            body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Map<String, String> headers = new TreeMap<>();
        exchange.getRequestHeaders().forEach((name, values) ->
                headers.put(name.toLowerCase(Locale.ROOT), String.join(",", values)));
        String path = exchange.getRequestURI().getPath();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        String query = rawQuery == null ? "" : URLDecoder.decode(rawQuery, StandardCharsets.UTF_8);
        Request request = new Request(exchange.getRequestMethod(), path, query, headers, body);
        requests.add(request);
        switch (path) {
            case "/shelf/auth/token" -> respond(exchange, 200,
                    "{\"token\":\"token-" + tokens.incrementAndGet() + "\",\"role\":\"ADMIN\",\"expiresIn\":" + expiresIn + "}");
            case "/api/events/notify" -> empty(exchange, 204);
            case "/shelf/echo" -> respond(exchange, 200, body);
            case "/shelf/bugs" -> listing(exchange, query);
            case "/shelf/reset" -> empty(exchange, resetStatus(resets.incrementAndGet()));
            case "/shelf/answer" -> respond(exchange,
                    answers.getOrDefault(request.bug().orElse(""), 404), "{}");
            default -> respond(exchange, 200, "{}");
        }
    }

    private int resetStatus(int count) {
        if (everyResetFails) {
            return 500;
        }
        return count == failingReset ? 503 : 204;
    }

    private void listing(HttpExchange exchange, String query) throws IOException {
        Answer override = listingOverride;
        if (override != null) {
            send(exchange, override);
            return;
        }
        String item = query.startsWith("item=") ? query.substring("item=".length()) : "";
        respond(exchange, 200, listings.getOrDefault(item, "[]"));
    }

    private void respond(HttpExchange exchange, int status, String json) throws IOException {
        send(exchange, new Answer(status, "application/json", json));
    }

    private void send(HttpExchange exchange, Answer answer) throws IOException {
        byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
        identity.ifPresent(name -> exchange.getResponseHeaders().set("X-Academy-Identity", name));
        exchange.getResponseHeaders().set("Content-Type", answer.contentType());
        exchange.sendResponseHeaders(answer.status(), bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private void empty(HttpExchange exchange, int status) throws IOException {
        identity.ifPresent(name -> exchange.getResponseHeaders().set("X-Academy-Identity", name));
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
