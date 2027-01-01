package academy.server;

import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The launcher's diagnose mode on a clone whose server build fails: it says where the build output is, with the
 * user's home as "~", points to the guide, writes no bundle and exits 1. Its lines also land in the launcher log.
 */
class DiagnoseLauncherIT {

    static final String GUIDE_LINE = "See docs/diagnostic-bundle.md, section \"When the build fails\", for what to send"
            + " instead.";

    @TempDir
    Path folder;

    Path clone;
    Path home;

    @BeforeEach
    void cloneWhoseBuildFails() throws IOException {
        clone = Files.createDirectories(folder.resolve("clone"));
        home = Files.createDirectories(folder.resolve("home"));
        Files.createDirectories(clone.resolve(".mvn"));
        Files.writeString(clone.resolve("pom.xml"), "<project/>");
        Path launcher = Files.createDirectories(clone.resolve("tools").resolve("launcher"));
        Files.copy(RepoRoot.find().resolve("tools").resolve("launcher").resolve("Academy.java"),
                launcher.resolve("Academy.java"));
        Files.writeString(clone.resolve("mvnw.cmd"), "@exit /b 1\r\n");
        Path mvnw = Files.writeString(clone.resolve("mvnw"), "#!/bin/sh\nexit 1\n");
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(mvnw, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-23")
    void aFailedBuildPrintsTwoLinesWritesNoBundleAndExits1() throws Exception {
        Path output = folder.resolve("output.txt");
        ProcessBuilder launcher = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                clone.resolve("tools").resolve("launcher").resolve("Academy.java").toString(), "diagnose", "--grade")
                .directory(clone.toFile()).redirectErrorStream(true).redirectOutput(output.toFile());
        launcher.environment().put("ACADEMY_HOME", home.toString());
        Process running = launcher.start();
        running.getOutputStream().close();
        assertThat(running.waitFor(120, TimeUnit.SECONDS)).as("the launcher ended within 120 s").isTrue();

        List<String> lines = Files.readAllLines(output, StandardCharsets.UTF_8);
        assertThat(running.exitValue()).as("exit code, output %s", lines).isEqualTo(1);
        assertThat(lines).hasSize(3).last().isEqualTo(GUIDE_LINE);
        assertThat(lines.get(1)).startsWith("Kalinka could not build the server, so it made no bundle. The build output"
                + " is in ").endsWith("academy-build.log.")
                .doesNotContain(System.getProperty("user.home"));
        if (folder.toRealPath().startsWith(Path.of(System.getProperty("user.home")).toRealPath())) {
            assertThat(lines.get(1)).contains(" is in ~");
        }
        assertThat(zipsBelow(folder)).as("zip files").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-08")
    void theLauncherLogHoldsEachLineWithItsUtcTimeAndLevel() throws Exception {
        Process running = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                clone.resolve("tools").resolve("launcher").resolve("Academy.java").toString(), "diagnose")
                .directory(clone.toFile()).redirectErrorStream(true)
                .redirectOutput(folder.resolve("output.txt").toFile()).start();
        running.getOutputStream().close();
        assertThat(running.waitFor(120, TimeUnit.SECONDS)).as("the launcher ended within 120 s").isTrue();

        List<String> log = Files.readAllLines(clone.resolve("target").resolve("academy-launcher.log"));
        assertThat(log).hasSize(3);
        assertThat(log.get(0)).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z INFO Building Kalinka .*");
        assertThat(log.get(2)).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z WARN " + "\\Q"
                + GUIDE_LINE + "\\E");
    }

    private static List<Path> zipsBelow(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(file -> file.getFileName().toString().endsWith(".zip")).toList();
        }
    }
}
