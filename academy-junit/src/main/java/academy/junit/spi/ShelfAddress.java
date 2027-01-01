package academy.junit.spi;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Where the lesson tests of this JVM find the Shelf, for engine use only.
 * It takes an explicit {@value ServerUrl#PROPERTY} as it is; else the default address, checked once before any
 * request with credentials, when it answers as the Kalinka server; else a Shelf started inside this JVM, which
 * {@link #endOfRun()} closes when the run ends.
 */
public final class ShelfAddress {

    /**
     * The in-process Shelf: a public static {@code start()}, then {@code baseUrl()} and {@code close()}. It is
     * found by reflection, so academy-junit needs no dependency on it.
     */
    public static final String IN_PROCESS_SHELF = "academy.shelf.http.ShelfHttpServer";
    private static final String IDENTITY_HEADER = "X-Academy-Identity";
    private static final String IDENTITY = "kalinka";
    private static final String HEALTH_PATH = "/actuator/health";
    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(300);
    private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(1);
    private static final String START_KALINKA = "./academy (on Windows: academy.cmd)";

    private static final System.Logger LOG = System.getLogger("academy.junit");
    private static final ShelfAddress JVM_DEFAULT = logging(ServerUrl.parse(ServerUrl.DEFAULT));
    private static volatile ShelfAddress forThisJvm = JVM_DEFAULT;

    // What the default address turned out to be, and the in-process Shelf when one runs.
    private sealed interface Resolution {

        /** The address the lesson tests send to. */
        ServerUrl url();
    }

    private record External(ServerUrl url) implements Resolution {
    }

    // No address may be used: every request fails with the reason, and nothing is sent anywhere.
    private record Refused(String reason) implements Resolution {

        @Override
        public ServerUrl url() {
            throw new IllegalStateException(reason());
        }
    }

    private record InProcess(ServerUrl url, Object shelf, Method close) implements Resolution {

        void stop() {
            try {
                close().invoke(shelf());
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Kalinka could not stop the built-in Shelf at " + url.base(), failure);
            }
        }
    }

    // What answered on the default address.
    private enum Answer { KALINKA, NOTHING, ANOTHER_PROGRAM }

    private final ServerUrl defaultAddress;
    private final String shelfClass;
    private final Consumer<String> notes;
    private final Consumer<String> warnings;
    private Optional<Resolution> resolution = Optional.empty();

    ShelfAddress(ServerUrl defaultAddress, String shelfClass, Consumer<String> notes, Consumer<String> warnings) {
        this.defaultAddress = Objects.requireNonNull(defaultAddress, "defaultAddress");
        this.shelfClass = Objects.requireNonNull(shelfClass, "shelfClass");
        this.notes = Objects.requireNonNull(notes, "notes");
        this.warnings = Objects.requireNonNull(warnings, "warnings");
    }

    /** The default address checked as in a learner's JVM: the messages go to the academy.junit logger. */
    static ShelfAddress logging(ServerUrl defaultAddress) {
        return new ShelfAddress(defaultAddress, IN_PROCESS_SHELF, message -> LOG.log(System.Logger.Level.INFO, message),
                message -> LOG.log(System.Logger.Level.WARNING, message));
    }

    /**
     * The address of the Shelf for the next request; throws IllegalArgumentException with a
     * learner-facing message when {@value ServerUrl#PROPERTY} is set and not valid.
     */
    public static ServerUrl resolved() {
        Optional<String> explicit = ServerUrl.explicit();
        return explicit.isPresent() ? ServerUrl.parse(explicit.get()) : forThisJvm.url();
    }

    /**
     * The server to tell about new results, at the address the tests use: the explicit
     * {@value ServerUrl#PROPERTY} as it is set, or the server address this JVM resolved. Empty
     * while the Shelf runs in process, when no address may be used, and before any check, so the
     * listener then sends nothing.
     */
    public static Optional<String> serverToTell() {
        Optional<String> explicit = ServerUrl.explicit();
        return explicit.isPresent() ? explicit : forThisJvm.serverAddress().map(ServerUrl::base);
    }

    /** Closes the in-process Shelf, if one runs; a later test run checks the default address again. */
    public static void endOfRun() {
        forThisJvm.close();
    }

    /** Tests only: this JVM resolves with {@code address} until {@link #useTheJvmDefault()}. */
    static void useForThisJvm(ShelfAddress address) {
        if (forThisJvm.hasResolved()) {
            throw new IllegalStateException("this JVM has already resolved the Shelf's address; call endOfRun() first");
        }
        forThisJvm = address;
    }

    /** Tests only: back to the default address of a learner's JVM. */
    static void useTheJvmDefault() {
        forThisJvm.close();
        forThisJvm = JVM_DEFAULT;
    }

    synchronized ServerUrl url() {
        if (resolution.isEmpty()) {
            resolution = Optional.of(resolve());
        }
        return resolution.get().url();
    }

    synchronized Optional<ServerUrl> serverAddress() {
        return resolution.filter(External.class::isInstance).map(Resolution::url);
    }

    synchronized boolean hasResolved() {
        return resolution.isPresent();
    }

    synchronized void close() {
        resolution.filter(InProcess.class::isInstance).map(InProcess.class::cast).ifPresent(InProcess::stop);
        resolution = Optional.empty();
    }

    private Resolution resolve() {
        return switch (probe()) {
            case KALINKA -> new External(defaultAddress);
            // Without the Shelf, a request then fails as with no server running.
            case NOTHING -> inProcess(notes, "Kalinka: no server is running, so your tests use a built-in copy of"
                    + " the Shelf. Your results are saved and show in the browser when you start "
                    + START_KALINKA + ".")
                    .orElseGet(() -> withoutTheShelf(new External(defaultAddress)));
            // Without the Shelf, that program must never get a request: the systemUnderTest spec sends the admin
            // password.
            case ANOTHER_PROGRAM -> inProcess(warnings, "Kalinka: a program that is not Kalinka answers at "
                    + defaultAddress.base() + ", so your tests use a built-in copy of the Shelf. To see your progress"
                    + " in the browser, stop that program and start " + START_KALINKA + ".")
                    .orElseGet(() -> withoutTheShelf(new Refused(noShelf())));
        };
    }

    private Optional<Resolution> inProcess(Consumer<String> sink, String message) {
        Optional<Resolution> started = theShelfClass().map(this::start);
        started.ifPresent(shelf -> sink.accept(message));
        return started;
    }

    private Resolution withoutTheShelf(Resolution instead) {
        warnings.accept(noShelf());
        return instead;
    }

    private String noShelf() {
        return "Kalinka: no Kalinka server is running at " + defaultAddress.base() + ", and this project cannot start"
                + " the built-in Shelf. Start the server with " + START_KALINKA + " and run the test again.";
    }

    // One GET of the health endpoint, without credentials: the Kalinka server names itself in its answer.
    private Answer probe() {
        HttpClient client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
        HttpRequest health = HttpRequest.newBuilder(URI.create(defaultAddress.base() + HEALTH_PATH))
                .timeout(ANSWER_TIMEOUT)
                .GET()
                .build();
        try {
            HttpResponse<Void> answer = client.send(health, HttpResponse.BodyHandlers.discarding());
            return answer.headers().allValues(IDENTITY_HEADER).contains(IDENTITY) ? Answer.KALINKA
                    : Answer.ANOTHER_PROGRAM;
        } catch (ConnectException | HttpConnectTimeoutException _) {
            // On loopback a listening program accepts at once; Windows takes about two seconds to
            // refuse a closed port, so a connect timeout means nothing listens there either.
            return Answer.NOTHING;
        } catch (IOException _) {
            // Something accepted the connection but gave no HTTP answer in time: not Kalinka.
            return Answer.ANOTHER_PROGRAM;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Kalinka: interrupted while checking " + defaultAddress.base(),
                    interrupted);
        }
    }

    private Optional<Class<?>> theShelfClass() {
        try {
            return Optional.of(Class.forName(shelfClass));
        } catch (ClassNotFoundException _) {
            return Optional.empty();
        }
    }

    private Resolution start(Class<?> shelf) {
        try {
            Method close = shelf.getMethod("close");
            Object server = shelf.getMethod("start").invoke(null);
            String base = (String) shelf.getMethod("baseUrl").invoke(server);
            return new InProcess(ServerUrl.parse(base), server, close);
        } catch (InvocationTargetException thrown) {
            Throwable cause = thrown.getCause();
            throw new IllegalStateException("Kalinka could not start the built-in Shelf: " + cause, cause);
        } catch (ReflectiveOperationException missing) {
            throw new IllegalStateException("Kalinka: " + shelfClass + " does not have the start(), baseUrl() and"
                    + " close() methods the grading engine calls (" + missing + ").", missing);
        }
    }
}
