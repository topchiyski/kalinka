package academy.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * A ratchet ledger read by DocsConsistencyTest. One entry per line; blank lines and lines
 * starting with # are ignored. Each entry is whitespace-separated words:
 * <ul>
 *   <li>pending-test-ids.txt: {@code <test ID, class, file or workflow/job> <step>}, for
 *       example {@code TEST-CONDITION-LOG-03 S06}. The ledger can only shrink: an entry that is
 *       implemented fails the build.</li>
 *   <li>known-doc-gaps.txt: {@code <rule> <ID> <finding>}, for example
 *       {@code rule1 TEST-CONDITION-ARCHITECTURE-01 cited in the matrix but defined in no spec}.
 *       An entry that is no longer a gap fails the build.</li>
 * </ul>
 */
record Ledger(Path file, List<Entry> entries) {

    record Entry(int line, List<String> words) {
        String word(int index) {
            return index < words.size() ? words.get(index) : "";
        }

        String rest(int from) {
            return from < words.size() ? String.join(" ", words.subList(from, words.size())) : "";
        }
    }

    static Ledger read(Path file) {
        List<Entry> entries = new ArrayList<>();
        if (!Files.exists(file)) {
            return new Ledger(file, entries);
        }
        try {
            List<String> lines = Files.readAllLines(file);
            for (int index = 0; index < lines.size(); index++) {
                String text = lines.get(index).strip();
                if (text.isEmpty() || text.startsWith("#")) {
                    continue;
                }
                entries.add(new Entry(index + 1, List.of(text.split("\\s+"))));
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
        return new Ledger(file, entries);
    }

    static Ledger empty() {
        return new Ledger(Path.of("(none)"), List.of());
    }

    boolean hasKey(String key) {
        return entries.stream().anyMatch(entry -> entry.word(0).equals(key));
    }
}
