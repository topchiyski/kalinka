package academy.testkit.naming;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The lists the plain names check reads, from academy-testkit/src/test/resources/plain-names/:
 * the keep list, the capital words, the public paths and the old forms (which live with the
 * fixtures, the only folder allowed to hold them). Each list is tab separated, one entry per line;
 * blank lines and lines starting with # are skipped. With them come the old terms of the word list
 * and the keep list's short and full forms, lowercase, which no word list row may hold.
 */
record PlainNamesLists(Set<String> allowedCapitalRuns, List<OldForm> oldForms, List<String> publicPaths,
                       Set<String> keepListTerms, List<OldTerm> oldTerms) {

    static final String KEEP_LIST = "keep-list.txt";
    static final String CAPITAL_WORDS = "capital-words.txt";
    static final String PUBLIC_PATHS = "public-paths.txt";
    static final String OLD_FORMS = "fixtures/old-forms.txt";

    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9]+");
    private static final Pattern CAPITAL_RUN = Pattern.compile("[0-9]*[A-Z][0-9]*[A-Z][A-Z0-9]*");
    private static final Pattern CAPITAL_WORD = Pattern.compile("[A-Z]{2,}");

    static PlainNamesLists read(Path folder, Path wordList) {
        Set<String> allowed = new TreeSet<>();
        Set<String> keepListTerms = new TreeSet<>();
        for (List<String> entry : entries(folder.resolve(KEEP_LIST), 5)) {
            allowed.addAll(capitalRunsOf(entry.getFirst()));
            keepListTerms.add(entry.get(0).toLowerCase(Locale.ROOT));
            keepListTerms.add(entry.get(1).toLowerCase(Locale.ROOT));
        }
        for (List<String> entry : entries(folder.resolve(CAPITAL_WORDS), 2)) {
            allowed.add(capitalWord(entry.getFirst(), folder.resolve(CAPITAL_WORDS)));
        }
        List<OldForm> oldForms = entries(folder.resolve(OLD_FORMS), 3).stream()
                .map(entry -> new OldForm(OldFormScope.valueOf(entry.get(0).toUpperCase(Locale.ROOT)),
                        Pattern.compile(entry.get(1)), entry.get(2)))
                .toList();
        List<String> publicPaths = entries(folder.resolve(PUBLIC_PATHS), 1).stream().map(List::getFirst).toList();
        List<OldTerm> oldTerms = WordList.read(wordList, keepListTerms);
        return new PlainNamesLists(Set.copyOf(allowed), oldForms, publicPaths, Set.copyOf(keepListTerms), oldTerms);
    }

    /** True when a run of capitals is on the keep list or is a capital word. */
    boolean allows(String capitalRun) {
        return allowedCapitalRuns.contains(capitalRun);
    }

    /** True when the text is two or more capitals, digits allowed, and nothing else. */
    static boolean isCapitalRun(String text) {
        return CAPITAL_RUN.matcher(text).matches();
    }

    private static List<String> capitalRunsOf(String shortForm) {
        List<String> runs = new ArrayList<>();
        Matcher token = TOKEN.matcher(shortForm);
        while (token.find()) {
            // Split as the check splits names, so that a kept name such as CodeQL lets its part QL through.
            PlainNamesCheck.words(token.group()).stream().filter(PlainNamesLists::isCapitalRun).forEach(runs::add);
        }
        return runs;
    }

    private static String capitalWord(String word, Path list) {
        if (!CAPITAL_WORD.matcher(word).matches()) {
            throw new IllegalStateException(list + ": \"" + word + "\" is not a whole word in capitals;"
                    + " a short form belongs on the keep list, with its full form");
        }
        return word;
    }

    private static List<List<String>> entries(Path list, int fields) {
        List<String> lines;
        try {
            lines = Files.readAllLines(list);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read " + list, failure);
        }
        List<List<String>> entries = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            List<String> entry = List.of(line.split("\t", -1));
            if (entry.size() != fields || entry.stream().anyMatch(String::isBlank)) {
                throw new IllegalStateException(list + ":" + (index + 1) + ": expected " + fields
                        + " tab-separated fields, none empty, found " + entry);
            }
            entries.add(entry);
        }
        return entries;
    }
}
