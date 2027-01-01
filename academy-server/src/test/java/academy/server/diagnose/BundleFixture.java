package academy.server.diagnose;

import academy.core.home.AcademyHome;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * A temporary folder that stands for a user's home, with an academy home and a Kalinka clone inside it, and a diagnose
 * command that answers as told, prints into a list and knows a fake user name and machine name.
 */
final class BundleFixture {

    static final String USER = "ana";
    static final String MACHINE = "LAPTOP-7";
    static final String SECRET = "hunter2";
    static final String EVENT_ID = "0193f2c1-7b3a-7c2e-9d41-5a6b7c8d9e0f";
    static final Instant NOW = Instant.parse("2026-12-16T07:00:00Z");
    static final String SETUP_NAME = "kalinka-setup-20261216-070000";
    static final String GRADE_NAME = "kalinka-grade-20261216-070000";
    static final String COURSE = "api-rest-assured";

    final Path userHome;
    final Path home;
    final Path clone;
    final Path tests;
    final List<String> console = new ArrayList<>();

    BundleFixture(Path folder) throws IOException {
        userHome = folder.toRealPath();
        home = Files.createDirectories(userHome.resolve("academy-home"));
        clone = Files.createDirectories(userHome.resolve("kalinka"));
        Files.createDirectories(clone.resolve(".mvn"));
        tests = Files.createDirectories(clone.resolve("courses").resolve(COURSE).resolve("src").resolve("test")
                .resolve("java"));
    }

    /** A line holding everything that names the person: the home path, the user, the machine and a secret. */
    String revealingLine() {
        return "home " + home + " user " + USER + " on " + MACHINE + " password=" + SECRET + " event " + EVENT_ID;
    }

    Masker masker() {
        return new Masker(userHome.toString(), List.of(USER, MACHINE));
    }

    /** Writes a file, its folders included, below the fake user's home. */
    Path write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    DiagnoseCommand command(Optional<String> answer) {
        return command(answer, environment(Map.of()));
    }

    DiagnoseCommand command(Optional<String> answer, EnvironmentReport environment) {
        return new DiagnoseCommand(new AcademyHome(home, AcademyHome.Source.SYSTEM_PROPERTY), Optional.of(clone),
                masker(), environment, new LearnerQuestion(() -> answer), Clock.fixed(NOW, ZoneOffset.UTC),
                console::add);
    }

    static EnvironmentReport environment(Map<String, String> variables) {
        Map<String, String> properties = Map.of("os.name", "Windows 11", "os.version", "10.0",
                "java.version", "25.0.5");
        return new EnvironmentReport(properties::get, variables::get, () -> true);
    }

    Path diagnostics() {
        return home.resolve("diagnostics");
    }

    /** Every file in the diagnostics folder, by name. */
    List<String> filesInDiagnostics() throws IOException {
        if (!Files.exists(diagnostics())) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(diagnostics())) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    /** The entries of a zip in the diagnostics folder, by name, in the order they were written. */
    Map<String, String> zip(String fileName) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        try (InputStream file = Files.newInputStream(diagnostics().resolve(fileName));
             ZipInputStream in = new ZipInputStream(file)) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                entries.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return entries;
    }
}
