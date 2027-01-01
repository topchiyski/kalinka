package academy.server;

import academy.testkit.RepoRoot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The words and phrases a learner must never read in a card or a message: the claims Kalinka must not make about a
 * result, and the testkit's lint lists of pressure and person phrases (lint rules LESSON-RULE-16 and LESSON-RULE-17).
 * The lists are matched as the testkit matches them: whole phrases in any case, curly apostrophes made straight,
 * contractions written out, hyphens as spaces, and {@code <n>} as a number.
 */
public final class PhraseLists {

    /** A practice card or message never claims more than practice: no exam, no certificate, nothing verified. */
    public static final List<String> CLAIM_WORDS = List.of("certified", "verified", "certificate", "istqb", "exam");

    private static final Path LINT = Path.of("academy-testkit", "src", "test", "resources", "lint");
    private static final List<String> LISTS = List.of("pressure-phrases.txt", "person-phrases.txt");
    private static final String NUMBER = "(?:[0-9][0-9,]*|one|two|three|four|five|six|seven|eight|nine|ten|eleven"
            + "|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|a few)";
    private static final List<Map.Entry<String, String>> CONTRACTIONS = List.of(
            Map.entry("won't", "will not"), Map.entry("can't", "cannot"), Map.entry("shan't", "shall not"),
            Map.entry("n't", " not"), Map.entry("'re", " are"), Map.entry("'ll", " will"),
            Map.entry("'ve", " have"), Map.entry("'m", " am"), Map.entry("'d", " would"));

    private PhraseLists() {
    }

    /** Every claim word and every listed phrase found in {@code text}; empty when the text is clean. */
    public static List<String> foundIn(String text) {
        String normalized = normalized(text);
        List<String> found = new ArrayList<>();
        for (String phrase : phrases()) {
            if (pattern(phrase).matcher(normalized).find()) {
                found.add(phrase);
            }
        }
        return found;
    }

    private static List<String> phrases() {
        List<String> phrases = new ArrayList<>(CLAIM_WORDS);
        Path lint = RepoRoot.find().resolve(LINT);
        for (String list : LISTS) {
            phrases.addAll(entries(lint.resolve(list)));
        }
        return phrases;
    }

    private static List<String> entries(Path list) {
        try {
            return Files.readAllLines(list, StandardCharsets.UTF_8).stream().map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
        } catch (IOException failure) {
            throw new UncheckedIOException("cannot read the lint list " + list, failure);
        }
    }

    private static String normalized(String text) {
        String plain = text.toLowerCase(Locale.ROOT).replaceAll("[‘’ʼ＇]", "'");
        for (Map.Entry<String, String> contraction : CONTRACTIONS) {
            plain = plain.replace(contraction.getKey(), contraction.getValue());
        }
        return plain.replaceAll("[-*_~]", " ").replaceAll("\\s+", " ").strip();
    }

    private static Pattern pattern(String phrase) {
        StringBuilder regex = new StringBuilder("(?<![a-z0-9])");
        String[] parts = normalized(phrase).split("<n>", -1);
        for (int part = 0; part < parts.length; part++) {
            regex.append(Pattern.quote(parts[part]));
            if (part < parts.length - 1) {
                regex.append(NUMBER);
            }
        }
        return Pattern.compile(regex.append("(?![a-z0-9])").toString());
    }
}
