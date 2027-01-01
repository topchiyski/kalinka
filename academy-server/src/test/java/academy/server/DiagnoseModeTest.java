package academy.server;

import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The server's diagnose mode, run as the launcher runs it: in a JVM of its own, from a working folder, with the clone
 * in the system property academy.repository. The person sees the command's lines and no log line.
 */
class DiagnoseModeTest {

    static final String DECOY = "only-the-decoy-folder-holds-this-line";
    static final Pattern LOG_LINE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}|\\b(TRACE|DEBUG|INFO|WARN|ERROR)\\b|SLF4J|"
            + "logback", Pattern.CASE_INSENSITIVE);

    // One run of the mode: its exit code, its output lines and its error stream.
    private record Run(int exit, List<String> output, String errors) {
    }

    @TempDir
    Path folder;

    Path home;
    Path clone;
    Path decoy;

    @BeforeEach
    void layout() throws IOException {
        home = Files.createDirectories(folder.resolve("home"));
        clone = Files.createDirectories(folder.resolve("clone"));
        Files.createDirectories(clone.resolve(".mvn"));
        Files.writeString(Files.createDirectories(clone.resolve("target")).resolve("academy-build.log"), "build ok");
        decoy = Files.createDirectories(folder.resolve("decoy"));
        Files.createDirectories(decoy.resolve(".mvn"));
        Files.writeString(Files.createDirectories(decoy.resolve("target")).resolve("academy-build.log"), DECOY);
        Files.writeString(Files.createDirectories(decoy.resolve("logs")).resolve("kalinka.log"), DECOY);
        Path decoyTests = Files.createDirectories(decoy.resolve("courses").resolve("api").resolve("src")
                .resolve("test").resolve("java"));
        Files.writeString(decoyTests.resolve("Decoy.java"), "// " + DECOY);
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-15")
    void theModePrintsOnlyItsOwnLinesAndLogsToTheHomesLogFile() throws Exception {
        Run run = diagnose(clone, List.of("-Dacademy.repository=" + clone));

        assertThat(run.exit()).as("exit code, output %s", run.output()).isZero();
        assertThat(run.errors()).as("error stream").isEmpty();
        assertThat(run.output()).first().isEqualTo("Kalinka made a setup bundle with these files:");
        assertThat(run.output()).as("output").noneMatch(line -> LOG_LINE.matcher(line).find())
                .allMatch(line -> line.startsWith("Kalinka ") || line.startsWith("  ") || line.startsWith("Bundle: "));
        assertThat(Files.readString(home.resolve("logs").resolve("kalinka.log")))
                .contains("diagnose wrote a setup bundle");
    }

    @Test
    @TestCase("SECURITY-29")
    void fromADecoyFolderTheModeReadsNothingThere() throws Exception {
        Run run = diagnose(decoy, List.of("-Dacademy.repository=" + clone), "--grade");

        assertThat(run.exit()).as("exit code, output %s", run.output()).isZero();
        assertThat(run.output()).as("output").noneMatch(line -> line.contains(DECOY) || line.contains("Decoy"));
        assertThat(bundleTexts()).as("bundle files").isNotEmpty().noneMatch(text -> text.contains(DECOY));
    }

    @Test
    @TestCase("SECURITY-29")
    void fromADecoyFolderWithoutThePropertyTheModeReadsNothingAndExits1() throws Exception {
        Run run = diagnose(decoy, List.of());

        assertThat(run.exit()).isEqualTo(1);
        assertThat(run.output()).containsExactly("Kalinka: diagnose needs the Kalinka folder. Run ./academy diagnose"
                + " in the clone (academy.cmd diagnose on Windows).");
        assertThat(run.errors()).as("error stream").isEmpty();
        assertThat(home.resolve("diagnostics")).doesNotExist();
    }

    private Run diagnose(Path workingFolder, List<String> properties, String... arguments) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> command = new ArrayList<>(List.of(java,
                "-cp", System.getProperty("java.class.path"), "-Dacademy.home=" + home));
        command.addAll(properties);
        command.add(AcademyServerApplication.class.getName());
        command.add("diagnose");
        command.addAll(List.of(arguments));
        Path output = folder.resolve("output.txt");
        Path errors = folder.resolve("errors.txt");
        Process process = new ProcessBuilder(command).directory(workingFolder.toFile())
                .redirectOutput(output.toFile()).redirectError(errors.toFile()).start();
        process.getOutputStream().close();
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("the diagnose mode did not end within 60 s");
        }
        return new Run(process.exitValue(), Files.readAllLines(output, StandardCharsets.UTF_8),
                Files.readString(errors, StandardCharsets.UTF_8));
    }

    private List<String> bundleTexts() throws IOException {
        List<String> texts = new ArrayList<>();
        try (Stream<Path> zips = Files.list(home.resolve("diagnostics"))) {
            for (Path zip : zips.toList()) {
                try (InputStream file = Files.newInputStream(zip); ZipInputStream in = new ZipInputStream(file)) {
                    for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                        texts.add(entry.getName() + "\n" + new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    }
                }
            }
        }
        return texts;
    }
}
