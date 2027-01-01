package academy.server.ide;

import java.nio.file.Path;

/**
 * A course file that passed every check.
 *
 * @param path         its real path, after every link is followed; it stays in the server
 * @param relativePath its path in the course folder, segments joined by "/"
 * @param line         the line to open it at, from 1 to its line count
 */
record OpenableFile(Path path, String relativePath, int line) implements FileCheck {

    String fileName() {
        return String.valueOf(path.getFileName());
    }
}
