package academy.restassured.content;

import academy.junit.spi.ServerUrl;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Starts the Kalinka server from its built jar as a process of its own, on 127.0.0.1 at a free
 * port, with this JVM's academy home and a clip folder under target/, and points the grading engine
 * at it, so a check sees the results page a learner sees after an IDE run. It runs only where nothing
 * can be recorded or reset: the academy home under target/ and no server on localhost:8080. It never
 * touches a running server, and the process ends with the check class.
 */
final class AcademyServerProcess implements BeforeAllCallback {

    private static final String JAR = "academy.server.jar";
    private static final Duration HEALTH_LIMIT = Duration.ofSeconds(60);
    static final Path LOG = Path.of("target", "ide-browser-server.log");
    private static final Path CLIPS = Path.of("target", "test-clips");

    private static final Namespace NAMESPACE = Namespace.create(AcademyServerProcess.class);
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    /** The server process of one check class; JUnit closes it with the class, which points the engine back. */
    private record RunningServer(Process process) implements AutoCloseable {

        @Override
        public void close() throws InterruptedException {
            System.clearProperty(ServerUrl.PROPERTY);
            process.destroy();
            try {
                if (!process.waitFor(15, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    process.waitFor(5, TimeUnit.SECONDS);
                }
            } finally {
                // Even when the wait is interrupted, no server outlives the check.
                if (process.isAlive()) {
                    process.destroyForcibly();
                }
            }
        }
    }

    @Override
    public void beforeAll(ExtensionContext context) throws IOException, InterruptedException {
        Path home = Path.of(System.getProperty("academy.home", ""));
        assertThat(ScaffoldRunner.isUnderTarget(home)).as(() -> "academy.home is " + home
                + "; this check runs only in the content profile, with the home under target/.").isTrue();
        assertThat(ScaffoldRunner.somethingAnswersOn(ScaffoldCompilesTest.SERVER_PORT))
                .as(ScaffoldCompilesTest.SERVER_ANSWERS).isFalse();
        String outside = System.getProperty(ServerUrl.PROPERTY);
        assertThat(outside).as(() -> ServerUrl.PROPERTY + " is set to " + outside
                + ". This check starts its own server. Unset it and run the content build again.").isNull();
        Path jar = Path.of(System.getProperty(JAR, ""));
        assertThat(Files.isRegularFile(jar)).as(() -> "No server jar at " + jar
                + ". Run the content build, which packages academy-server first.").isTrue();

        String url = "http://127.0.0.1:" + freePort();
        Process process = start(jar, home, url);
        context.getStore(NAMESPACE).put(RunningServer.class, new RunningServer(process));
        awaitHealth(process, url);
        System.setProperty(ServerUrl.PROPERTY, url);
    }

    /** The body of GET /api/progress, which the results page reads. */
    static String progress() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(System.getProperty(ServerUrl.PROPERTY) + "/api/progress"))
                .header("Accept", "application/json").GET().build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(() -> "GET /api/progress answered " + response.statusCode())
                .isEqualTo(200);
        return response.body();
    }

    private static Process start(Path jar, Path home, String url) throws IOException {
        Files.createDirectories(LOG.getParent());
        ProcessBuilder builder = new ProcessBuilder(javaExecutable(), "-jar", jar.toString(),
                "--server.port=" + URI.create(url).getPort(),
                "--academy.clips.folder=" + CLIPS.toAbsolutePath())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.to(LOG.toFile()));
        builder.environment().put("ACADEMY_HOME", home.toAbsolutePath().toString());
        return builder.start();
    }

    private static void awaitHealth(Process process, String url) throws InterruptedException {
        long deadline = System.nanoTime() + HEALTH_LIMIT.toNanos();
        HttpRequest health = HttpRequest.newBuilder(URI.create(url + "/actuator/health")).GET().build();
        while (System.nanoTime() < deadline) {
            if (!process.isAlive()) {
                fail("The server stopped while starting; see " + LOG.toAbsolutePath());
            }
            if (answers(health)) {
                return;
            }
            Thread.sleep(250);
        }
        fail("The server did not answer /actuator/health within " + HEALTH_LIMIT.toSeconds() + " s; see "
                + LOG.toAbsolutePath());
    }

    private static boolean answers(HttpRequest health) throws InterruptedException {
        try {
            return HTTP.send(health, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (IOException notListeningYet) {
            // The port refuses connections until the server has started.
            return false;
        }
    }

    private static int freePort() throws IOException {
        // Port 0 takes one from the system's ephemeral range, which lies above 8080 on every platform we run.
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }

    private static String javaExecutable() {
        boolean windows = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
        return Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java").toString();
    }
}
