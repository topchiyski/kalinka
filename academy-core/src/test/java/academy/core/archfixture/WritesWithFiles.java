package academy.core.archfixture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** ArchUnit fixture: a class outside academy.core.log that writes a file through Files. Never run. */
public final class WritesWithFiles {

    private WritesWithFiles() {
    }

    static void write(Path home) throws IOException {
        Files.writeString(home.resolve("events.jsonl"), "{}\n");
    }
}
