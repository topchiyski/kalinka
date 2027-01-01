package academy.core.log;

import academy.core.event.Envelope;
import academy.core.event.Event;
import academy.core.event.Events;
import academy.core.event.ProgressReset;
import academy.core.redact.Redactor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Reset with archive and its undo: files are moved, never overwritten and never deleted. */
class LogArchiveTest {

    static final Instant NOW = Instant.parse("2026-12-05T17:10:02.123Z");
    static final String FIRST_ARCHIVE = "events-2026-12-05T17-10-02.123Z.jsonl";
    static final String SECOND_ARCHIVE = "events-2026-12-05T17-10-02.123Z-2.jsonl";

    @TempDir
    Path home;

    final List<String> warnings = new ArrayList<>();

    EventLog log() {
        return new EventLog(home, Duration.ofSeconds(2), warnings::add, new Redactor(null));
    }

    LogArchive archive() {
        return new LogArchive(log(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void aResetMovesTheLogToTheArchiveAndStartsALogWithOneResetLineNamingIt() throws IOException {
        byte[] before = logWith(Events.testFinished(), Events.lessonViewed("rest-assured/01-first-request/theory-1"));

        ResetOutcome outcome = archive().reset(Events.envelope("server"));

        assertThat(outcome).isEqualTo(new ResetDone(Optional.of(FIRST_ARCHIVE)));
        assertThat(Files.readAllBytes(home.resolve("archive").resolve(FIRST_ARCHIVE)))
                .as("the archive holds the old log byte for byte").isEqualTo(before);
        List<Event> events = new EventLogReader(home, warnings::add).readAll();
        assertThat(events).hasSize(1);
        assertThat(events.getFirst()).isInstanceOf(ProgressReset.class);
        assertThat(((ProgressReset) events.getFirst()).archive()).contains(FIRST_ARCHIVE);
        assertThat(warnings).isEmpty();
    }

    @Test
    void twoResetsInTheSameMillisecondGetTwoArchivesAndNoFileIsOverwritten() throws IOException {
        byte[] first = logWith(Events.testFinished());
        LogArchive archive = archive();

        ResetOutcome one = archive.reset(Events.envelope("server"));
        byte[] second = Files.readAllBytes(home.resolve("events.jsonl"));
        ResetOutcome two = archive.reset(Events.envelope("server"));

        assertThat(one).isEqualTo(new ResetDone(Optional.of(FIRST_ARCHIVE)));
        assertThat(two).isEqualTo(new ResetDone(Optional.of(SECOND_ARCHIVE)));
        assertThat(Files.readAllBytes(home.resolve("archive").resolve(FIRST_ARCHIVE))).isEqualTo(first);
        assertThat(Files.readAllBytes(home.resolve("archive").resolve(SECOND_ARCHIVE))).isEqualTo(second);
        assertThat(archivedNames()).containsExactlyInAnyOrder(FIRST_ARCHIVE, SECOND_ARCHIVE);
    }

    @Test
    void aResetOfAHomeWithoutALogStartsALogWhoseResetNamesNoArchive() {
        ResetOutcome outcome = archive().reset(Events.envelope("server"));

        assertThat(outcome).isEqualTo(new ResetDone(Optional.empty()));
        List<Event> events = new EventLogReader(home, warnings::add).readAll();
        assertThat(events).singleElement().isInstanceOf(ProgressReset.class);
        assertThat(((ProgressReset) events.getFirst()).archive()).isEmpty();
        assertThat(home.resolve("archive")).doesNotExist();
    }

    @Test
    void aResetWhileTheLogStaysLockedIsRefusedAndMovesNothing() throws IOException {
        byte[] before = logWith(Events.testFinished());
        EventLog locked = new EventLog(home, Duration.ofMillis(50), warnings::add, new Redactor(null), channel -> null);

        ResetOutcome outcome = new LogArchive(locked, Clock.fixed(NOW, ZoneOffset.UTC)).reset(Events.envelope("server"));

        assertThat(outcome).isInstanceOf(ResetRefused.class);
        assertThat(((ResetRefused) outcome).reason()).contains("locked");
        assertThat(Files.readAllBytes(home.resolve("events.jsonl"))).isEqualTo(before);
        assertThat(home.resolve("archive")).doesNotExist();
    }

    @Test
    void anUndoRightAfterAResetPutsTheOldLogBackAndKeepsTheResetLogAsAnArchive() throws IOException {
        byte[] before = logWith(Events.testFinished(), Events.lessonViewed("rest-assured/01-first-request/theory-1"));
        LogArchive archive = archive();
        archive.reset(Events.envelope("server"));
        byte[] resetLog = Files.readAllBytes(home.resolve("events.jsonl"));

        UndoOutcome outcome = archive.undoReset();

        assertThat(outcome).isEqualTo(new UndoRestored(FIRST_ARCHIVE));
        assertThat(Files.readAllBytes(home.resolve("events.jsonl"))).isEqualTo(before);
        assertThat(archivedNames()).as("nothing is deleted: the reset log is kept under its own name")
                .containsExactly(SECOND_ARCHIVE);
        assertThat(Files.readAllBytes(home.resolve("archive").resolve(SECOND_ARCHIVE))).isEqualTo(resetLog);
    }

    @Test
    void anUndoAfterANewResultIsRefusedNamesTheArchiveAndChangesNothing() throws IOException {
        logWith(Events.testFinished());
        LogArchive archive = archive();
        archive.reset(Events.envelope("server"));
        assertThat(log().append(Events.lessonViewed("rest-assured/02-response-bodies/theory-1")))
                .isEqualTo(AppendResult.WRITTEN);
        byte[] before = Files.readAllBytes(home.resolve("events.jsonl"));

        UndoOutcome outcome = archive.undoReset();

        assertThat(outcome).isEqualTo(new UndoRefused(UndoRefusal.NEW_RESULTS, Optional.of(FIRST_ARCHIVE)));
        assertThat(Files.readAllBytes(home.resolve("events.jsonl"))).isEqualTo(before);
        assertThat(archivedNames()).containsExactly(FIRST_ARCHIVE);
    }

    @Test
    void anUndoWhenAResultLandedAheadOfTheResetLineIsRefusedAndChangesNothing() throws IOException {
        Path archived = Files.createDirectories(home.resolve("archive")).resolve(FIRST_ARCHIVE);
        Files.writeString(archived, "{}\n", StandardCharsets.UTF_8);
        byte[] before = logWith(Events.testFinished(),
                new ProgressReset(Events.envelope("server"), Optional.of(FIRST_ARCHIVE)));

        UndoOutcome outcome = archive().undoReset();

        assertThat(outcome).as("undo needs a log that holds the reset line and nothing else")
                .isEqualTo(new UndoRefused(UndoRefusal.NEW_RESULTS, Optional.of(FIRST_ARCHIVE)));
        assertThat(Files.readAllBytes(home.resolve("events.jsonl"))).isEqualTo(before);
        assertThat(archivedNames()).containsExactly(FIRST_ARCHIVE);
    }

    @Test
    void anUndoOfAnUndoIsRefusedBecauseTheLogHoldsNoResetLine() throws IOException {
        logWith(Events.testFinished());
        LogArchive archive = archive();
        archive.reset(Events.envelope("server"));
        archive.undoReset();
        byte[] before = Files.readAllBytes(home.resolve("events.jsonl"));

        UndoOutcome outcome = archive.undoReset();

        assertThat(outcome).isEqualTo(new UndoRefused(UndoRefusal.NO_RESET, Optional.empty()));
        assertThat(Files.readAllBytes(home.resolve("events.jsonl"))).isEqualTo(before);
    }

    @Test
    void anUndoWithoutALogIsRefused() {
        assertThat(archive().undoReset()).isEqualTo(new UndoRefused(UndoRefusal.NO_RESET, Optional.empty()));
        assertThat(home.resolve("events.jsonl")).doesNotExist();
    }

    @Test
    void anUndoWhoseArchiveIsGoneIsRefusedAndChangesNothing() throws IOException {
        logWith(new ProgressReset(Events.envelope("server"), Optional.of(FIRST_ARCHIVE)));
        byte[] before = Files.readAllBytes(home.resolve("events.jsonl"));

        UndoOutcome outcome = archive().undoReset();

        assertThat(outcome).isEqualTo(new UndoRefused(UndoRefusal.ARCHIVE_MISSING, Optional.of(FIRST_ARCHIVE)));
        assertThat(Files.readAllBytes(home.resolve("events.jsonl"))).isEqualTo(before);
        assertThat(home.resolve("archive")).doesNotExist();
    }

    @Test
    void anUndoOfAResetThatNamesNoArchiveIsRefused() throws IOException {
        logWith(new ProgressReset(Events.envelope("server")));

        assertThat(archive().undoReset()).isEqualTo(new UndoRefused(UndoRefusal.NO_RESET, Optional.empty()));
    }

    @Test
    void anUndoWhileTheLogStaysLockedIsRefusedAndChangesNothing() throws IOException {
        logWith(Events.testFinished());
        archive().reset(Events.envelope("server"));
        byte[] before = Files.readAllBytes(home.resolve("events.jsonl"));
        EventLog locked = new EventLog(home, Duration.ofMillis(50), warnings::add, new Redactor(null), channel -> null);

        UndoOutcome outcome = new LogArchive(locked, Clock.fixed(NOW, ZoneOffset.UTC)).undoReset();

        assertThat(outcome).isEqualTo(new UndoRefused(UndoRefusal.LOCKED, Optional.empty()));
        assertThat(Files.readAllBytes(home.resolve("events.jsonl"))).isEqualTo(before);
        assertThat(archivedNames()).containsExactly(FIRST_ARCHIVE);
    }

    @Test
    void theResetLineIsAValidEventLineWithTheArchiveName() throws IOException {
        logWith(Events.testFinished());

        archive().reset(new Envelope(1, "reset-1", NOW, "server", "s"));

        String line = Files.readString(home.resolve("events.jsonl"), StandardCharsets.UTF_8).strip();
        assertThat(line).isEqualTo("{\"v\":1,\"id\":\"reset-1\",\"ts\":\"2026-12-05T17:10:02.123Z\","
                + "\"type\":\"progress.reset\",\"source\":\"server\",\"session\":\"s\",\"archive\":\"" + FIRST_ARCHIVE + "\"}");
    }

    byte[] logWith(Event... events) throws IOException {
        for (Event event : events) {
            assertThat(log().append(event)).isEqualTo(AppendResult.WRITTEN);
        }
        return Files.readAllBytes(home.resolve("events.jsonl"));
    }

    List<String> archivedNames() throws IOException {
        try (Stream<Path> files = Files.list(home.resolve("archive"))) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }
}
