package academy.testkit;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A list of phrases a learner must never read (lint rules LESSON-RULE-16 and LESSON-RULE-17),
 * matched as whole phrases in any letter case. The text and the entries pass the same normalizer,
 * so "you're" with a curly apostrophe matches the entry "you are". It judges words only, never tone.
 */
record BannedPhrases(List<Phrase> phrases) {

    /** One entry: its text as written in the list, and the pattern that finds it. */
    record Phrase(String text, Pattern pattern) {
    }

    private static final String NUMBER = "(?:[0-9][0-9,]*|one|two|three|four|five|six|seven|eight|nine|ten|eleven"
            + "|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|a few)";
    // Checked in this order: won't and can't before the general n't.
    private static final List<Map.Entry<String, String>> CONTRACTIONS = List.of(
            Map.entry("won't", "will not"), Map.entry("can't", "cannot"), Map.entry("shan't", "shall not"),
            Map.entry("n't", " not"), Map.entry("'re", " are"), Map.entry("'ll", " will"),
            Map.entry("'ve", " have"), Map.entry("'m", " am"), Map.entry("'d", " would"));

    static BannedPhrases read(Path list) {
        return new BannedPhrases(Ledger.read(list).entries().stream()
                .map(entry -> entry.rest(0))
                .map(text -> new Phrase(text, pattern(text)))
                .toList());
    }

    /** The entries found in the text, in list order. */
    List<String> foundIn(String text) {
        String normalized = normalized(text);
        return phrases.stream().filter(phrase -> phrase.pattern().matcher(normalized).find())
                .map(Phrase::text).toList();
    }

    /** Lower case, straight apostrophes, contractions written out, hyphens and markup as spaces. */
    static String normalized(String text) {
        String plain = text.toLowerCase(Locale.ROOT).replaceAll("[‘’ʼ＇]", "'");
        for (Map.Entry<String, String> contraction : CONTRACTIONS) {
            plain = plain.replace(contraction.getKey(), contraction.getValue());
        }
        return plain.replaceAll("[-*_~]", " ").replaceAll("\\s+", " ").strip();
    }

    private static Pattern pattern(String entry) {
        StringBuilder regex = new StringBuilder("(?<![a-z0-9])");
        String[] parts = normalized(entry).split("<n>", -1);
        for (int index = 0; index < parts.length; index++) {
            regex.append(Pattern.quote(parts[index]));
            if (index < parts.length - 1) {
                regex.append(NUMBER);
            }
        }
        return Pattern.compile(regex.append("(?![a-z0-9])").toString());
    }
}
