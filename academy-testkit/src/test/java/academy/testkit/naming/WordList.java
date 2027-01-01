package academy.testkit.naming;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The word list, contracts/word-list.md: one plain word per idea, the old terms it replaces and where
 * they are banned. It holds words only; short forms live on the keep list, and a term in both fails.
 */
final class WordList {

    static final String PATH = "contracts/word-list.md";

    private static final List<String> HEADER = List.of("Word", "Meaning", "Replaces", "Banned in");
    private static final int WORD = 0;
    private static final int REPLACES = 2;
    private static final int BANNED_IN = 3;

    private WordList() {
    }

    /** The old terms of the word list's table, in the order of its rows; a row that breaks a rule fails loudly. */
    static List<OldTerm> read(Path file, Set<String> keepListTerms) {
        List<String> lines = lines(file);
        List<OldTerm> terms = new ArrayList<>();
        for (int index = firstRow(file, lines); index < lines.size() && isRow(lines.get(index)); index++) {
            String where = file + ":" + (index + 1);
            terms.addAll(termsOf(where, cells(where, lines.get(index)), keepListTerms));
        }
        return List.copyOf(terms);
    }

    /** The lines of the word list with every row's Replaces cell left empty: the one place an old term may stand. */
    static List<String> withoutOldTerms(List<String> lines) {
        List<String> kept = new ArrayList<>(lines);
        int header = headerRow(lines);
        for (int index = header + 2; header >= 0 && index < lines.size() && isRow(lines.get(index)); index++) {
            List<String> cells = new ArrayList<>(cells(PATH + ":" + (index + 1), lines.get(index)));
            cells.set(REPLACES, "");
            kept.set(index, "| " + String.join(" | ", cells) + " |");
        }
        return kept;
    }

    private static List<OldTerm> termsOf(String where, List<String> cells, Set<String> keepListTerms) {
        String word = cells.get(WORD);
        requireAWord(where, word);
        requireOffTheKeepList(where, word, keepListTerms);
        String replaces = cells.get(REPLACES);
        String bannedIn = cells.get(BANNED_IN);
        if (replaces.isEmpty() && bannedIn.isEmpty()) {
            // A kept work term: explained here, replaces nothing.
            return List.of();
        }
        BannedIn scope = BannedIn.named(bannedIn).orElseThrow(() -> new IllegalStateException(where
                + ": Banned in is \"" + bannedIn + "\"; write everywhere or prose, or leave it empty with Replaces"));
        List<OldTerm> terms = new ArrayList<>();
        for (String term : replaces.split(",")) {
            String oldTerm = term.strip();
            if (oldTerm.isEmpty()) {
                throw new IllegalStateException(where + ": Replaces has an empty term in \"" + replaces
                        + "\"; give the old terms, comma separated, or leave Replaces and Banned in both empty");
            }
            requireOffTheKeepList(where, oldTerm, keepListTerms);
            terms.add(OldTerm.of(oldTerm, word, scope));
        }
        return terms;
    }

    private static void requireAWord(String where, String word) {
        if (word.isEmpty()) {
            throw new IllegalStateException(where + ": the Word cell is empty; every row names its plain word");
        }
        for (String part : word.split("[\\s-]+")) {
            if (PlainNamesLists.isCapitalRun(part)) {
                throw new IllegalStateException(where + ": the word \"" + word + "\" is a run of capitals; a short"
                        + " form belongs on the keep list, with its full form");
            }
        }
    }

    private static void requireOffTheKeepList(String where, String term, Set<String> keepListTerms) {
        if (keepListTerms.contains(term.toLowerCase(Locale.ROOT))) {
            throw new IllegalStateException(where + ": \"" + term + "\" is also on the keep list; a term has one"
                    + " home, so a short form and its full form stay on the keep list only");
        }
    }

    private static int firstRow(Path file, List<String> lines) {
        int header = headerRow(lines);
        if (header < 0) {
            throw new IllegalStateException(file + ": no table with the header | " + String.join(" | ", HEADER)
                    + " |");
        }
        return header + 2;
    }

    private static int headerRow(List<String> lines) {
        for (int index = 0; index < lines.size(); index++) {
            if (isRow(lines.get(index)) && rawCells(lines.get(index)).equals(HEADER)) {
                return index;
            }
        }
        return -1;
    }

    private static boolean isRow(String line) {
        return line.startsWith("|");
    }

    private static List<String> cells(String where, String row) {
        List<String> cells = rawCells(row);
        if (!row.strip().endsWith("|") || cells.size() != HEADER.size()) {
            throw new IllegalStateException(where + ": expected a row of " + HEADER.size() + " cells, "
                    + String.join(", ", HEADER) + ", between | signs; found " + row);
        }
        return cells;
    }

    private static List<String> rawCells(String row) {
        String line = row.strip();
        String inner = line.endsWith("|") && line.length() > 1
                ? line.substring(1, line.length() - 1)
                : line.substring(1);
        return Arrays.stream(inner.split("\\|", -1)).map(String::strip).toList();
    }

    private static List<String> lines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read " + file, failure);
        }
    }
}
