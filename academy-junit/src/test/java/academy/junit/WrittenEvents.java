package academy.junit;

import academy.core.event.Event;
import academy.core.event.TestFinished;
import academy.core.log.EventLog;
import academy.core.log.EventLogReader;
import academy.testkit.SchemaAssert;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Reads what a test's listener wrote. Every line passes {@link SchemaAssert#assertValidEvent}
 * first (the contract check runs before any other check), so no test can look at an event that
 * breaks the contract.
 */
final class WrittenEvents {

    private WrittenEvents() {
    }

    /** The raw lines of the log in {@code home}, each checked against the event schema. */
    static List<String> lines(Path home) {
        Path file = home.resolve(EventLog.FILE_NAME);
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8).stream()
                    .filter(line -> !line.isBlank())
                    .toList();
            lines.forEach(SchemaAssert::assertValidEvent);
            return lines;
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    /** The test.finished events in {@code home}, after the schema check of every line. */
    static List<TestFinished> testFinished(Path home) {
        int lineCount = lines(home).size();
        List<Event> events = new EventLogReader(home, warning -> {
            throw new AssertionError("reader warned: " + warning);
        }).readAll();
        if (events.size() != lineCount) {
            throw new AssertionError("read " + events.size() + " events from " + lineCount + " lines");
        }
        return events.stream().map(TestFinished.class::cast).toList();
    }
}
