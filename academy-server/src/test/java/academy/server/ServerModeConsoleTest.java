package academy.server;

import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The server started as the launcher starts it, in a JVM of its own, with a home lookup that warns: the warning names a
 * file under the user's home, and the console shows it with that home as "~", never as the path.
 */
class ServerModeConsoleTest {

    static final String WARNING = "has no academy.home value";

    @TempDir
    Path folder;

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-01")
    void aHomeLookupWarningReachesTheConsoleWithTheUsersHomeAsATilde() throws Exception {
        Path userHome = Files.createDirectories(folder.resolve("person"));
        Path clone = Files.createDirectories(userHome.resolve("clone"));
        Files.createDirectories(clone.resolve(".mvn"));
        Files.writeString(clone.resolve("academy.local.properties"), "# no value yet\n", StandardCharsets.UTF_8);

        Process server = start(userHome, clone);
        try {
            Await.until(Duration.ofSeconds(60), () -> console().contains(WARNING), "the home lookup's warning");
        } finally {
            server.destroyForcibly().waitFor();
        }

        assertThat(console()).as("the server's console")
                .contains(WARNING)
                .doesNotContain(userHome.toString())
                .doesNotContain(userHome.toString().replace('\\', '/'));
        assertThat(console()).as("the warning names the clone's file with the user's home as ~")
                .contains("~" + File.separator + "clone" + File.separator + "academy.local.properties " + WARNING);
    }

    // The user's home of the new JVM is a temporary folder, so the server's default home is there too.
    private Process start(Path userHome, Path clone) throws IOException {
        List<String> command = List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", System.getProperty("java.class.path"), "-Duser.home=" + userHome,
                "-Dacademy.log.folder=" + folder.resolve("logs"), AcademyServerApplication.class.getName(),
                "--server.port=0");
        ProcessBuilder builder = new ProcessBuilder(command).directory(clone.toFile())
                .redirectOutput(folder.resolve("output.txt").toFile())
                .redirectError(folder.resolve("errors.txt").toFile());
        builder.environment().remove("ACADEMY_HOME");
        Process server = builder.start();
        server.getOutputStream().close();
        return server;
    }

    private String console() {
        try {
            return read(folder.resolve("output.txt")) + read(folder.resolve("errors.txt"));
        } catch (IOException unreadable) {
            throw new UncheckedIOException("the server's console files cannot be read", unreadable);
        }
    }

    // The console may be in another encoding; a byte that is not UTF-8 becomes a replacement character, not a failure.
    private static String read(Path file) throws IOException {
        return Files.exists(file) ? new String(Files.readAllBytes(file), StandardCharsets.UTF_8) : "";
    }
}
