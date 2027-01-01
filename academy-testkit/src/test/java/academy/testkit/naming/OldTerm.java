package academy.testkit.naming;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * One old term of the word list's Replaces column: the term as written, its lowercase words, the plain
 * word to write instead and where the term is banned.
 */
record OldTerm(String term, List<String> words, String plainWord, BannedIn bannedIn) {

    static OldTerm of(String term, String plainWord, BannedIn bannedIn) {
        List<String> words = Arrays.stream(term.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(word -> !word.isEmpty())
                .toList();
        return new OldTerm(term, words, plainWord, bannedIn);
    }

    /**
     * True when the lowercase words hold this term: its words in a row, or all of them joined into one
     * word. The last word may be plural.
     */
    boolean isIn(List<String> lowercaseWords) {
        String joined = String.join("", words);
        for (int start = 0; start < lowercaseWords.size(); start++) {
            if (isFormOf(lowercaseWords.get(start), joined) || startsAt(lowercaseWords, start)) {
                return true;
            }
        }
        return false;
    }

    /** What the check advises in place of this term. */
    String writeInstead() {
        return "write \"" + plainWord + "\" instead (" + WordList.PATH + ")";
    }

    private boolean startsAt(List<String> text, int start) {
        int last = words.size() - 1;
        if (start + last >= text.size()) {
            return false;
        }
        for (int index = 0; index < last; index++) {
            if (!text.get(start + index).equals(words.get(index))) {
                return false;
            }
        }
        return isFormOf(text.get(start + last), words.get(last));
    }

    private static boolean isFormOf(String word, String singular) {
        return word.equals(singular) || word.equals(singular + "s") || word.equals(singular + "es");
    }
}
