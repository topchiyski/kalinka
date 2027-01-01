package academy.core.archfixture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** ArchUnit fixture: reading files outside academy.core.log is allowed. Never run. */
public final class OnlyReads {

    private OnlyReads() {
    }

    static String read(Path file) throws IOException {
        return Files.exists(file) ? Files.readString(file) : "";
    }
}
