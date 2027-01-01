package academy.core.log;

import academy.core.event.Envelope;
import academy.core.event.Event;
import academy.core.event.ProgressReset;
import academy.core.home.PathContainment;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Reset with archive and its undo (technical design 6.2). A reset moves the log into the home's archive folder
 * and starts a new log with a {@code progress.reset} line that names the archive; an undo right after it moves
 * the archive back. Files are only moved, never overwritten, truncated or deleted, and only inside the home.
 */
public final class LogArchive {

    /** The folder inside the academy home that holds archived logs. */
    public static final String FOLDER = "archive";

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH-mm-ss.SSS'Z'")
            .withZone(ZoneOffset.UTC);
    private static final Pattern ARCHIVE_NAME =
            Pattern.compile("events-\\d{4}-\\d{2}-\\d{2}T\\d{2}-\\d{2}-\\d{2}\\.\\d{3}Z(-\\d+)?\\.jsonl");

    private final EventLog log;
    private final Path home;
    private final Clock clock;

    public LogArchive(EventLog log) {
        this(log, Clock.systemUTC());
    }

    LogArchive(EventLog log, Clock clock) {
        this.log = Objects.requireNonNull(log, "log");
        this.home = log.file().getParent();
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Moves the log to a new archive file and starts a new log with one {@code progress.reset} line naming it.
     * A home without a log gets a log whose reset line names no archive.
     */
    public ResetOutcome reset(Envelope envelope) {
        Objects.requireNonNull(envelope, "envelope");
        try {
            return log.whileLocked(() -> rotate(envelope))
                    .orElseGet(() -> new ResetRefused(
                            log.file() + " stayed locked by another writer; nothing was moved"));
        } catch (NoSuchFileException _) {
            return restart(envelope, Optional.empty());
        } catch (IOException failure) {
            return new ResetRefused("could not reset " + log.file() + " (" + failure
                    + "); every event is kept in the home");
        }
    }

    /**
     * Moves the archive named by the log's reset line back in place, and keeps the reset log as a new archive.
     * Refused unless the reset line is the log's one event.
     */
    public UndoOutcome undoReset() {
        try {
            return log.whileLocked(this::restoreArchive)
                    .orElseGet(() -> new UndoRefused(UndoRefusal.LOCKED, Optional.empty()));
        } catch (NoSuchFileException _) {
            return new UndoRefused(UndoRefusal.NO_RESET, Optional.empty());
        } catch (IOException | UncheckedIOException _) {
            return new UndoRefused(UndoRefusal.REFUSED_BY_FILE_SYSTEM, Optional.empty());
        }
    }

    private ResetOutcome rotate(Envelope envelope) throws IOException {
        Path folder;
        try {
            folder = PathContainment.resolveInside(home, FOLDER);
        } catch (IllegalArgumentException outside) {
            return new ResetRefused(outside.getMessage()); // SECURITY-06: the archive folder leads out of the home
        }
        return restart(envelope, Optional.of(moveToArchive(folder)));
    }

    private ResetOutcome restart(Envelope envelope, Optional<Path> archived) {
        Optional<String> name = archived.map(file -> file.getFileName().toString());
        if (log.append(new ProgressReset(envelope, name)) == AppendResult.WRITTEN) {
            return new ResetDone(name);
        }
        try {
            if (archived.isPresent()) {
                Files.move(archived.get(), log.file()); // no replace: puts the earlier log back as it was
            }
        } catch (IOException failure) {
            return new ResetRefused("could not write the reset line, and the earlier log stays in "
                    + archived.get() + " (" + failure + ")");
        }
        return new ResetRefused("could not write the reset line to " + log.file() + "; the log is as it was");
    }

    private Path moveToArchive(Path folder) throws IOException {
        Files.createDirectories(folder);
        String stamp = STAMP.format(clock.instant());
        for (int attempt = 1; ; attempt++) {
            Path target = folder.resolve("events-" + stamp + (attempt == 1 ? "" : "-" + attempt) + ".jsonl");
            try {
                Files.move(log.file(), target); // no replace: an archive is never overwritten
                return target;
            } catch (FileAlreadyExistsException _) {
                // An earlier reset in the same millisecond took this name; the next number is free or taken too.
            }
        }
    }

    private UndoOutcome restoreArchive() throws IOException {
        // The ingest side warns about corrupt lines; reading them here again would warn twice.
        List<Event> events = new EventLogReader(home, warning -> { }).readAll();
        int last = lastResetIndex(events);
        Optional<String> archive = last < 0 ? Optional.empty() : ((ProgressReset) events.get(last)).archive();
        if (archive.isEmpty()) {
            return new UndoRefused(UndoRefusal.NO_RESET, Optional.empty());
        }
        if (events.size() > 1) {
            // Only a log that holds the reset line alone; a result that raced ahead of it stays in this log.
            return new UndoRefused(UndoRefusal.NEW_RESULTS, archive);
        }
        Optional<Path> archived = archivedFile(archive.get());
        if (archived.isEmpty()) {
            return new UndoRefused(UndoRefusal.ARCHIVE_MISSING, archive);
        }
        return swap(archived.get(), archive.get());
    }

    private static int lastResetIndex(List<Event> events) {
        for (int index = events.size() - 1; index >= 0; index--) {
            if (events.get(index) instanceof ProgressReset) {
                return index;
            }
        }
        return -1;
    }

    private Optional<Path> archivedFile(String name) {
        if (!ARCHIVE_NAME.matcher(name).matches()) {
            return Optional.empty(); // SECURITY-06: a name read from the log is never followed out of the folder
        }
        Path file;
        try {
            file = PathContainment.resolveInside(home, FOLDER + "/" + name);
        } catch (IllegalArgumentException _) {
            return Optional.empty(); // SECURITY-06: the archive folder leads out of the home
        }
        return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
    }

    private UndoOutcome swap(Path archived, String name) throws IOException {
        Path resetLog = moveToArchive(archived.getParent());
        try {
            Files.move(archived, log.file()); // no replace: a log another process started is never overwritten
        } catch (FileAlreadyExistsException _) {
            return new UndoRefused(UndoRefusal.NEW_RESULT_DURING_UNDO, Optional.of(name));
        } catch (IOException _) {
            Files.move(resetLog, log.file());
            return new UndoRefused(UndoRefusal.REFUSED_BY_FILE_SYSTEM, Optional.of(name));
        }
        return new UndoRestored(name);
    }
}
