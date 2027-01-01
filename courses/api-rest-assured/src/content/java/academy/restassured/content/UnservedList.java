package academy.restassured.content;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A list that only shrinks: course content the Shelf does not serve yet, one key per line with the
 * item it belongs to. A line that starts with {@code #} is a comment.
 */
record UnservedList(Path file, List<Entry> entries) {

    /** One line: the key, the item and the 1-based line number. */
    record Entry(String key, String item, int line) {
    }

    static UnservedList read(Path file) {
        List<String> lines;
        try {
            lines = Files.readAllLines(file);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read " + file, unreadable);
        }
        List<Entry> entries = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index).strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] words = line.split("\\s+");
            if (words.length != 2) {
                throw new IllegalArgumentException(file + " line " + (index + 1) + ": a line holds a key and an item, "
                        + "separated by a space. Found \"" + line + "\".");
            }
            entries.add(new Entry(words[0], words[1], index + 1));
        }
        return new UnservedList(file, List.copyOf(entries));
    }

    Set<String> keys() {
        return entries.stream().map(Entry::key).collect(Collectors.toUnmodifiableSet());
    }
}
