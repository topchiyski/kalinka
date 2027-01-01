package academy.restassured.content;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** The learner's event log in an academy home at one moment: whether it exists, its size and its time. */
record ProgressSnapshot(boolean exists, long size, long modifiedMillis) {

    static ProgressSnapshot of(Path home) {
        Path events = home.resolve("events.jsonl");
        if (!Files.exists(events)) {
            return new ProgressSnapshot(false, 0, 0);
        }
        try {
            return new ProgressSnapshot(true, Files.size(events), Files.getLastModifiedTime(events).toMillis());
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read the size of " + events, unreadable);
        }
    }
}
