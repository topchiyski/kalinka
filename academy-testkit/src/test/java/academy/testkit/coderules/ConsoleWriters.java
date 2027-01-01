package academy.testkit.coderules;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The classes that may print to the console, each named with its file: the dated list console-writers.txt, one line
 * per class, as file | class | why | dated | review.
 */
final class ConsoleWriters {

    /** Where the list lives, from the repository root. */
    static final String LIST = "academy-testkit/src/test/resources/code-rules/console-writers.txt";

    private static final int FIELDS = 5;

    private final Set<Writer> writers;

    private record Writer(String path, String className) {
    }

    private ConsoleWriters(Set<Writer> writers) {
        this.writers = writers;
    }

    /** The list of this repository. */
    static ConsoleWriters read(Path root) {
        Path list = root.resolve(LIST);
        try {
            return of(Files.readAllLines(list, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read the list of console writers " + list, failure);
        }
    }

    /** The writers these lines name; a comment line starts with #, and a line without five fields is refused. */
    static ConsoleWriters of(List<String> lines) {
        Set<Writer> writers = new HashSet<>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] fields = line.split("\\|", -1);
            if (fields.length != FIELDS) {
                throw new IllegalStateException("A line of the console writers list has " + fields.length
                        + " fields, expected 5 (file | class | why | dated | review): " + line);
            }
            writers.add(new Writer(fields[0].strip(), fields[1].strip()));
        }
        return new ConsoleWriters(Set.copyOf(writers));
    }

    /** True when the list names this class for this file, its path from the repository root. */
    boolean allows(String path, String className) {
        return writers.contains(new Writer(path, className));
    }
}
