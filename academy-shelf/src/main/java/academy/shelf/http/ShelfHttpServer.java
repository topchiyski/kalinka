package academy.shelf.http;

import academy.shelf.ShelfApi;
import academy.shelf.ShelfRequest;
import academy.shelf.ShelfResponse;
import academy.shelf.guard.GuardRules;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.concurrent.CompletableFuture;

/**
 * The Shelf on the JDK's own HTTP server, for a test JVM that has no Kalinka server to call. It
 * listens on 127.0.0.1 on a free port, applies the localhost guard as the Kalinka server does,
 * and hands every request under {@code /shelf} to {@link ShelfApi}. It translates and decides
 * nothing, and its one thread is a daemon thread, so it never keeps a test run alive.
 */
public final class ShelfHttpServer implements AutoCloseable {

    private static final String CLIENT_HEADER = "X-Academy-Client";
    private static final InetAddress LOOPBACK = InetAddress.ofLiteral("127.0.0.1");

    private final HttpServer server;

    private ShelfHttpServer(HttpServer server) {
        this.server = server;
    }

    /** A new Shelf with its seed data, listening on 127.0.0.1 on a free port. */
    public static ShelfHttpServer start() {
        ShelfApi shelf = new ShelfApi();
        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress(LOOPBACK, 0), 0);
        } catch (IOException failure) {
            throw new UncheckedIOException("The in-process Shelf could not listen on 127.0.0.1", failure);
        }
        // No executor: the server's one dispatcher thread answers, and the Shelf answers in microseconds.
        server.createContext("/", exchange -> answer(shelf, exchange));
        startOnADaemonThread(server);
        return new ShelfHttpServer(server);
    }

    /** Scheme, host and port, for example {@code http://127.0.0.1:50731}. */
    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** Stops listening at once; the server's thread ends with it. */
    @Override
    public void close() {
        server.stop(0);
    }

    private static void answer(ShelfApi shelf, HttpExchange exchange) throws IOException {
        try (exchange) {
            write(response(shelf, exchange), exchange);
        }
    }

    private static ShelfResponse response(ShelfApi shelf, HttpExchange exchange) throws IOException {
        String path = containerPath(exchange.getRequestURI());
        if (!GuardRules.allows(exchange.getRequestMethod(), path, exchange.getRequestHeaders().getFirst("Host"),
                Optional.ofNullable(exchange.getRequestHeaders().get("Origin")).orElse(List.of()),
                exchange.getRequestHeaders().getFirst(CLIENT_HEADER), exchange.getLocalAddress().getPort())) {
            return ownAnswer(403);
        }
        if (!GuardRules.isShelf(path)) {
            // Only the Shelf runs in process: the server's other paths do not exist here.
            return ownAnswer(404);
        }
        return shelf.answer(shelfRequest(exchange));
    }

    private static ShelfRequest shelfRequest(HttpExchange exchange) throws IOException {
        URI uri = exchange.getRequestURI();
        return new ShelfRequest(exchange.getRequestMethod(), uri.getRawPath(),
                Optional.ofNullable(uri.getRawQuery()).orElse(""), exchange.getRequestHeaders(),
                exchange.getRequestBody().readAllBytes());
    }

    // An answer of this server, not of the Shelf: the status, the identity header, no body.
    private static ShelfResponse ownAnswer(int status) {
        SequencedMap<String, String> headers = new LinkedHashMap<>();
        headers.put(ShelfApi.IDENTITY_HEADER, ShelfApi.IDENTITY);
        return new ShelfResponse(status, headers, new byte[0]);
    }

    private static void write(ShelfResponse answer, HttpExchange exchange) throws IOException {
        answer.headers().forEach(exchange.getResponseHeaders()::set);
        byte[] body = answer.body();
        // The JDK server reads a length of 0 as a chunked body of unknown length; -1 means no body.
        exchange.sendResponseHeaders(answer.status(), body.length == 0 ? -1 : body.length);
        exchange.getResponseBody().write(body);
    }

    /**
     * The path the guard sees, as a servlet container gives it to a filter: path parameters
     * dropped, percent-decoded, {@code .} and {@code ..} segments resolved. So
     * {@code /shelf/../api} is {@code /api}, as on the Kalinka server.
     */
    static String containerPath(URI uri) {
        String withoutParameters = uri.getRawPath().replaceAll(";[^/]*", "");
        Deque<String> segments = new ArrayDeque<>();
        // URLDecoder reads "+" as a space, which only a query does; in a path it stays a plus.
        String decoded = URLDecoder.decode(withoutParameters.replace("+", "%2B"), StandardCharsets.UTF_8);
        for (String segment : decoded.split("/", -1)) {
            switch (segment) {
                case "", "." -> {
                    // an empty or a current-folder segment adds nothing
                }
                case ".." -> segments.pollLast();
                default -> segments.addLast(segment);
            }
        }
        return "/" + String.join("/", segments);
    }

    // HttpServer's dispatcher thread takes the daemon flag of the thread that calls start().
    private static void startOnADaemonThread(HttpServer server) {
        CompletableFuture.runAsync(server::start, task -> Thread.ofPlatform().daemon().start(task)).join();
    }
}
