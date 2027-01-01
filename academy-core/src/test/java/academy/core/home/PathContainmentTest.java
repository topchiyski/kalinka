package academy.core.home;

import academy.core.event.Envelope;
import academy.core.event.LessonViewed;
import academy.core.event.ProgressReset;
import academy.core.log.AppendResult;
import academy.core.log.EventLog;
import academy.core.log.LogArchive;
import academy.core.log.ResetDone;
import academy.core.log.ResetOutcome;
import academy.core.log.ResetRefused;
import academy.core.log.UndoOutcome;
import academy.core.log.UndoRefusal;
import academy.core.log.UndoRefused;
import academy.core.log.UndoRestored;
import academy.core.redact.Redactor;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

class PathContainmentTest {

    @TempDir
    Path scratch;

    /**
     * SECURITY-06: names with "..", absolute names and symlinks out of the home are refused; every name
     * that is accepted resolves to a path inside the home, so a reset built on it never writes
     * outside. The symlink cases are skipped, with a reason, where this OS cannot create links.
     */
    @TestCase("SECURITY-06")
    @TestFactory
    Stream<DynamicTest> resolvedPathsStayInsideTheHome() throws IOException {
        Path home = Files.createDirectories(scratch.resolve("home"));
        Path outside = Files.createDirectories(scratch.resolve("outside"));
        List<DynamicTest> tests = new ArrayList<>();

        for (String name : List.of("..", "../events.jsonl", "archive/../../x", "archive/..", "a/b/../../../x",
                "..\\x", "archive\\..\\..\\x", "../home/archive/x", "archive/x/../y")) {
            tests.add(dynamicTest("refuses .. in " + name, () -> assertRefused(home, name, "contains ..")));
        }
        String absolute = home.getRoot().resolve("etc").resolve("passwd").toString();
        for (String name : List.of(absolute, outside.toString(), "/etc/passwd", "\\x")) {
            tests.add(dynamicTest("refuses absolute " + name, () -> assertRefused(home, name, "absolute path")));
        }
        for (String name : List.of("", "   ")) {
            tests.add(dynamicTest("refuses blank \"" + name + "\"", () -> assertRefused(home, name, "empty")));
        }
        for (String name : List.of(".", "./", "archive/.")) {
            String expected = name.equals("archive/.") ? null : "inside the home";
            tests.add(dynamicTest("refuses the home itself or a folder name: " + name, () -> {
                if (expected == null) {
                    assertThat(PathContainment.resolveInside(home, name)).isEqualTo(home.resolve("archive"));
                } else {
                    assertRefused(home, name, expected);
                }
            }));
        }
        tests.add(dynamicTest("refuses a name the file system cannot hold", () ->
                assertRefused(home, "bad\0name", "not a valid path")));
        for (String name : List.of("events.jsonl", "archive/events-2026-11-17T10-15-02Z.jsonl", "a/./b")) {
            tests.add(dynamicTest("accepts " + name, () -> {
                Path resolved = PathContainment.resolveInside(home, name);
                assertThat(resolved).isEqualTo(home.toAbsolutePath().normalize().resolve(name).normalize());
                assertThat(resolved.startsWith(home)).as("inside the home").isTrue();
                assertThat(resolved).isNotEqualTo(home);
            }));
        }
        tests.add(dynamicTest("compares real paths: the existing part is resolved, the missing rest appended", () -> {
            Files.createDirectories(home.resolve("archive"));
            assertThat(PathContainment.realPath(home.resolve("archive/new/events.jsonl")))
                    .isEqualTo(home.toRealPath().resolve("archive").resolve("new").resolve("events.jsonl"));
            assertThat(PathContainment.realPath(home)).isEqualTo(home.toRealPath());
            Path nothingExists = Path.of("no-such-folder-p08", "events.jsonl");
            assertThat(PathContainment.realPath(nothingExists)).as("no part exists").isEqualTo(nothingExists);
        }));
        tests.add(dynamicTest("refuses a symlink that leads out of the home", () -> {
            Path link = symlinkOrSkip(home.resolve("escape"), outside);
            assertRefused(home, "escape/events.jsonl", "symbolic link");
            assertRefused(home, link.getFileName().toString(), "symbolic link");
        }));
        tests.add(dynamicTest("accepts names under a home that is itself a symlink", () -> {
            Path linkedHome = symlinkOrSkip(scratch.resolve("linked-home"), home);
            Path resolved = PathContainment.resolveInside(linkedHome, "archive/events.jsonl");
            assertThat(resolved).isEqualTo(linkedHome.resolve("archive/events.jsonl"));
        }));
        tests.add(dynamicTest("accepts a symlink that stays inside the home", () -> {
            Path inside = Files.createDirectories(home.resolve("real-archive"));
            symlinkOrSkip(home.resolve("archive-link"), inside);
            assertThat(PathContainment.resolveInside(home, "archive-link/x.jsonl"))
                    .isEqualTo(home.resolve("archive-link/x.jsonl"));
        }));
        return tests.stream();
    }

    /** SECURITY-06, reset clause: a reset and its undo create, move and write files only inside the home. */
    @TestCase("SECURITY-06")
    @Test
    void aResetAndItsUndoWriteOnlyInsideTheHome() throws IOException {
        Path home = Files.createDirectories(scratch.resolve("home"));
        Path outside = Files.createDirectories(scratch.resolve("outside"));
        EventLog log = new EventLog(home, Duration.ofSeconds(2), warning -> { }, new Redactor(null));
        assertThat(log.append(new LessonViewed(Envelope.now("test", "s"), "rest-assured/01-first-request/theory-1")))
                .isEqualTo(AppendResult.WRITTEN);
        List<Path> before = filesUnder(scratch);
        LogArchive archive = new LogArchive(log);

        ResetOutcome reset = archive.reset(Envelope.now("server", "s"));
        UndoOutcome undo = archive.undoReset();

        assertThat(reset).isInstanceOf(ResetDone.class);
        assertThat(undo).isInstanceOf(UndoRestored.class);
        List<Path> added = new ArrayList<>(filesUnder(scratch));
        added.removeAll(before);
        assertThat(added).as("files the reset and the undo left behind").isNotEmpty()
                .allSatisfy(file -> assertThat(file.toAbsolutePath().normalize())
                        .startsWith(home.toAbsolutePath().normalize()));
        assertThat(filesUnder(outside)).isEmpty();
    }

    /** SECURITY-06, reset clause: an archive name read from the log that leads out of the home is never followed. */
    @TestCase("SECURITY-06")
    @Test
    void anUndoRefusesAnArchiveNameFromTheLogThatLeadsOutOfTheHome() throws IOException {
        Path home = Files.createDirectories(scratch.resolve("home"));
        Path outside = Files.createDirectories(scratch.resolve("outside"));
        Path bait = Files.writeString(outside.resolve("x.jsonl"), "not the learner's log\n");
        EventLog log = new EventLog(home, Duration.ofSeconds(2), warning -> { }, new Redactor(null));
        assertThat(log.append(new ProgressReset(Envelope.now("server", "s"), Optional.of("../../outside/x.jsonl"))))
                .isEqualTo(AppendResult.WRITTEN);
        byte[] logBefore = Files.readAllBytes(home.resolve("events.jsonl"));

        UndoOutcome undo = new LogArchive(log).undoReset();

        assertThat(undo).isEqualTo(new UndoRefused(UndoRefusal.ARCHIVE_MISSING, Optional.of("../../outside/x.jsonl")));
        assertThat(Files.readAllBytes(home.resolve("events.jsonl"))).isEqualTo(logBefore);
        assertThat(Files.readString(bait)).isEqualTo("not the learner's log\n");
        assertThat(filesUnder(outside)).containsExactly(bait);
    }

    /** SECURITY-06, reset clause: an archive folder that is a symbolic link out of the home is refused. */
    @TestCase("SECURITY-06")
    @Test
    void aResetRefusesAnArchiveFolderThatLeadsOutOfTheHome() throws IOException {
        Path home = Files.createDirectories(scratch.resolve("home"));
        Path outside = Files.createDirectories(scratch.resolve("outside"));
        EventLog log = new EventLog(home, Duration.ofSeconds(2), warning -> { }, new Redactor(null));
        assertThat(log.append(new LessonViewed(Envelope.now("test", "s"), "rest-assured/01-first-request/theory-1")))
                .isEqualTo(AppendResult.WRITTEN);
        symlinkOrSkip(home.resolve("archive"), outside);
        byte[] logBefore = Files.readAllBytes(home.resolve("events.jsonl"));

        ResetOutcome reset = new LogArchive(log).reset(Envelope.now("server", "s"));

        assertThat(reset).isInstanceOf(ResetRefused.class);
        assertThat(((ResetRefused) reset).reason()).contains("symbolic link");
        assertThat(Files.readAllBytes(home.resolve("events.jsonl"))).isEqualTo(logBefore);
        assertThat(filesUnder(outside)).isEmpty();
    }

    private static List<Path> filesUnder(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).toList();
        }
    }

    private static void assertRefused(Path home, String name, String reason) {
        assertThatThrownBy(() -> PathContainment.resolveInside(home, name))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Kalinka refused the name")
                .hasMessageContaining(reason);
    }

    private static Path symlinkOrSkip(Path link, Path target) {
        try {
            return Files.createSymbolicLink(link, target);
        } catch (IOException | UnsupportedOperationException | SecurityException refused) {
            Assumptions.abort("this OS user cannot create symbolic links (" + refused
                    + "); on Windows that needs developer mode or administrator rights");
            throw new AssertionError("unreachable");
        }
    }
}
