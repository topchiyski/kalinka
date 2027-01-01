package academy.core.log;

import academy.core.Warnings;
import academy.core.event.Event;
import academy.core.event.EventJson;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The tolerant reader of {@code <home>/events.jsonl} (NON-FUNCTIONAL-REQUIREMENT-4, TEST-CONDITION-LOG-02 to
 * TEST-CONDITION-LOG-09). It skips a corrupt, newer-version or incomplete line with one warning naming its line number,
 * and never creates a file or folder; file content never causes an exception, and I/O failures surface as
 * {@link UncheckedIOException}.
 */
public final class EventLogReader {

    private static final System.Logger DEBUG_LOG = System.getLogger(Warnings.LOGGER);

    private final Path file;
    private final Consumer<String> warnings;

    public EventLogReader(Path home) {
        this(home, Warnings.systemLogger());
    }

    public EventLogReader(Path home, Consumer<String> warnings) {
        this.file = Objects.requireNonNull(home, "home").resolve(EventLog.FILE_NAME).toAbsolutePath().normalize();
        this.warnings = Objects.requireNonNull(warnings, "warnings");
    }

    /** The log file this reader reads, as an absolute normalized path. */
    public Path file() {
        return file;
    }

    /** Every valid event in the file, in file order. */
    public List<Event> readAll() {
        return readFrom(0).events();
    }

    /**
     * The valid events from byte {@code offset} on, plus the offset to continue from. Line numbers
     * in warnings count from the start of the file. When the file is shorter than {@code offset},
     * the result is empty and the offset stays.
     */
    public ReadResult readFrom(long offset) {
        if (offset < 0) {
            throw new IllegalArgumentException("offset must not be negative, was " + offset);
        }
        byte[] content;
        try {
            // The whole file (NON-FUNCTIONAL-REQUIREMENT-6: under 10 MB per learner), so line numbers count from its
            // start.
            content = Files.readAllBytes(file);
        } catch (NoSuchFileException _) {
            return new ReadResult(List.of(), offset, 0);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read " + file, unreadable);
        }
        if (offset >= content.length) {
            return new ReadResult(List.of(), offset, 0);
        }
        return parse(content, (int) offset);
    }

    private ReadResult parse(byte[] content, int offset) {
        int lineNumber = lineNumberAt(content, offset);
        int start = offset == 0 && hasBom(content) ? 3 : offset;
        List<EventJson.Parsed> lines = new ArrayList<>();
        for (int position = start; position < content.length; position++) {
            if (content[position] == '\n') {
                readLine(new String(content, start, position - start, StandardCharsets.UTF_8), lineNumber)
                        .ifPresent(lines::add);
                start = position + 1;
                lineNumber++;
            }
        }
        warnIfIncomplete(content, start, lineNumber);
        return collect(lines, start);
    }

    private static int lineNumberAt(byte[] content, int offset) {
        int lineNumber = 1;
        for (int position = 0; position < offset; position++) {
            if (content[position] == '\n') {
                lineNumber++;
            }
        }
        return lineNumber;
    }

    private static boolean hasBom(byte[] content) {
        return content.length >= 3
                && (content[0] & 0xFF) == 0xEF && (content[1] & 0xFF) == 0xBB && (content[2] & 0xFF) == 0xBF;
    }

    private Optional<EventJson.Parsed> readLine(String raw, int lineNumber) {
        String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
        if (line.isBlank()) {
            return Optional.empty();
        }
        EventJson.Parsed parsed = EventJson.parse(line);
        switch (parsed) {
            case EventJson.Parsed.Corrupt corrupt -> warnings.accept("Kalinka: skipped corrupt line " + lineNumber
                    + " of " + file + ": " + corrupt.reason());
            case EventJson.Parsed.UnsupportedVersion newer -> warnings.accept("Kalinka: skipped line " + lineNumber
                    + " of " + file + ": event version v=" + newer.version()
                    + " is newer than this Kalinka supports (v=" + Event.VERSION + ")");
            case EventJson.Parsed.Valid valid -> {
                // Nothing to warn about.
            }
            case EventJson.Parsed.UnknownType unknownType -> {
                // Nothing to warn about: an unknown type is skipped without a warning.
            }
        }
        return Optional.of(parsed);
    }

    private void warnIfIncomplete(byte[] content, int start, int lineNumber) {
        if (start < content.length
                && !new String(content, start, content.length - start, StandardCharsets.UTF_8).isBlank()) {
            warnings.accept("Kalinka: skipped line " + lineNumber + " of " + file
                    + ": it is incomplete (no line end yet), as after a crash mid-write");
        }
    }

    private ReadResult collect(List<EventJson.Parsed> lines, int nextOffset) {
        List<Event> events = new ArrayList<>();
        int unknown = 0;
        for (EventJson.Parsed line : lines) {
            switch (line) {
                case EventJson.Parsed.Valid valid -> events.add(valid.event());
                case EventJson.Parsed.UnknownType unknownType -> unknown++;
                case EventJson.Parsed.Corrupt corrupt -> {
                    // Warned about when the line was read.
                }
                case EventJson.Parsed.UnsupportedVersion newer -> {
                    // Warned about when the line was read.
                }
            }
        }
        if (unknown > 0) {
            DEBUG_LOG.log(System.Logger.Level.DEBUG, "skipped {0} line(s) of unknown type in {1}", unknown, file);
        }
        return new ReadResult(events, nextOffset, unknown);
    }
}
