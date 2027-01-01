package academy.restassured.content;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** The planted-bug catalog of the course as rows a check can compare: one row per bug. */
record BugCatalog(List<Row> rows) {

    static final String FILE = "courses/api-rest-assured/authoring/planted-bug-catalog.md";
    private static final String ROW_START = "| `";
    private static final String NO_HINT = "(none)";
    private static final int CELLS = 7;

    /** One bug: its catalog cells that the checks read, and its 1-based line in the catalog. */
    record Row(String id, String item, String origin, Optional<String> hint, boolean hidden, int line) {
    }

    /** The rows of the catalog's bug tables: each line that starts with a backticked ID and has seven cells. */
    static BugCatalog read(Path file) {
        List<String> lines;
        try {
            lines = Files.readAllLines(file);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read the catalog " + file, unreadable);
        }
        List<Row> rows = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            List<String> cells = cells(lines.get(index));
            if (lines.get(index).startsWith(ROW_START) && cells.size() == CELLS) {
                rows.add(row(cells, index + 1));
            }
        }
        return new BugCatalog(List.copyOf(rows));
    }

    Optional<Row> row(String id) {
        return rows.stream().filter(row -> row.id().equals(id)).findFirst();
    }

    List<Row> rowsOf(String item) {
        return rows.stream().filter(row -> row.item().equals(item)).toList();
    }

    /** The items, in catalog order, whose every row is a bug the Shelf implements. */
    List<String> itemsServedBy(Set<String> implemented) {
        Set<String> items = new LinkedHashSet<>();
        rows.forEach(row -> items.add(row.item()));
        return items.stream()
                .filter(item -> rowsOf(item).stream().allMatch(row -> implemented.contains(row.id())))
                .toList();
    }

    private static Row row(List<String> cells, int line) {
        String hint = cells.get(5);
        return new Row(unquoted(cells.get(0)), unquoted(cells.get(1)), cells.get(4),
                hint.equals(NO_HINT) ? Optional.empty() : Optional.of(hint), cells.get(6).equals("yes"), line);
    }

    private static List<String> cells(String line) {
        String inner = line.strip();
        if (!inner.startsWith("|") || !inner.endsWith("|") || inner.length() < 2) {
            return List.of();
        }
        return Arrays.stream(inner.substring(1, inner.length() - 1).split("\\|", -1)).map(String::strip).toList();
    }

    private static String unquoted(String cell) {
        return cell.replace("`", "").strip();
    }
}
