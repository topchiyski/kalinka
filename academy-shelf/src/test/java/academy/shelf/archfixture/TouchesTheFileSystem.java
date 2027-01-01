package academy.shelf.archfixture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Breaks TEST-CONDITION-ARCHITECTURE-05 and TEST-CONDITION-ARCHITECTURE-07: a Shelf class that reads and writes a file.
 * Never run.
 */
public class TouchesTheFileSystem {

    String read(Path file) throws IOException {
        return Files.readString(file);
    }

    void write(Path file) throws IOException {
        Files.writeString(file, "books");
    }
}
