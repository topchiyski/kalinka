package academy.testkit.naming;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The old terms of the word list, looked for in one public file and in the names on its path. A term
 * banned everywhere counts in file and folder names, identifiers, keys and every kind of text, its
 * words split as names are split. A term banned in prose counts only in prose (Markdown text and code
 * spans, Java comments, YAML), on its words as written, so a name such as a class name never holds it.
 */
final class OldTerms {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]+");
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9]+");
    private static final Pattern HEADING = Pattern.compile("\\s{0,3}#");
    private static final String FRONT_MATTER_FENCE = "---";

    private final List<OldTerm> terms;

    OldTerms(List<OldTerm> terms) {
        this.terms = List.copyOf(terms);
    }

    /** The old terms in one file or folder name; the path is the name's own path. */
    List<Finding> inName(String path, String name) {
        List<String> words = wordsOfNames(name);
        return terms.stream()
                .filter(term -> term.bannedIn() == BannedIn.EVERYWHERE && term.isIn(words))
                .map(term -> new Finding(path, 0, FindingKind.OLD_TERM_FILE_NAME, term.term(), term.writeInstead()))
                .toList();
    }

    /** The old terms in the text of one file, by where each stands. */
    List<Finding> inFile(String relative, List<String> lines) {
        if (relative.endsWith(".java")) {
            return inJava(relative, JavaText.of(lines));
        }
        if (relative.endsWith(".md")) {
            return inMarkdown(relative, relative.equals(WordList.PATH) ? WordList.withoutOldTerms(lines) : lines);
        }
        if (relative.endsWith(".yml") || relative.endsWith(".yaml")) {
            return inProse(relative, lines, index -> FindingKind.OLD_TERM_PROSE);
        }
        return inOtherText(relative, lines, FindingKind.OLD_TERM_OTHER_TEXT);
    }

    private List<Finding> inJava(String relative, JavaText java) {
        List<Finding> findings = new ArrayList<>();
        findings.addAll(inIdentifiers(relative, java.code()));
        findings.addAll(inProse(relative, java.comments(), index -> FindingKind.OLD_TERM_PROSE));
        findings.addAll(inOtherText(relative, java.literals(), FindingKind.OLD_TERM_OTHER_TEXT));
        return findings;
    }

    private List<Finding> inMarkdown(String relative, List<String> lines) {
        MarkdownText markdown = MarkdownText.of(lines);
        int frontMatterEnd = frontMatterEnd(lines);
        List<Finding> findings = new ArrayList<>(inProse(relative, markdown.prose(),
                index -> markdownKind(lines.get(index), index, frontMatterEnd)));
        findings.addAll(inProse(relative, markdown.codeSpans(), index -> FindingKind.OLD_TERM_PROSE));
        findings.addAll(inOtherText(relative, markdown.fenced(), FindingKind.OLD_TERM_OTHER_TEXT));
        return findings;
    }

    // One identifier at a time: two names side by side, one ending a statement and one starting the next, are
    // not a phrase.
    private List<Finding> inIdentifiers(String relative, List<String> code) {
        List<Finding> findings = new ArrayList<>();
        for (int index = 0; index < code.size(); index++) {
            Matcher name = NAME.matcher(code.get(index));
            while (name.find()) {
                List<String> words = wordsOfNames(name.group());
                for (OldTerm term : terms) {
                    if (term.bannedIn() == BannedIn.EVERYWHERE && term.isIn(words)) {
                        findings.add(new Finding(relative, index + 1, FindingKind.OLD_TERM_IDENTIFIER, term.term(),
                                term.writeInstead()));
                    }
                }
            }
        }
        return findings;
    }

    private List<Finding> inOtherText(String relative, List<String> lines, FindingKind kind) {
        List<Finding> findings = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            List<String> words = wordsOfNames(lines.get(index));
            for (OldTerm term : terms) {
                if (term.bannedIn() == BannedIn.EVERYWHERE && term.isIn(words)) {
                    findings.add(new Finding(relative, index + 1, kind, term.term(), term.writeInstead()));
                }
            }
        }
        return findings;
    }

    private List<Finding> inProse(String relative, List<String> lines, IntFunction<FindingKind> kindOfLine) {
        List<Finding> findings = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            List<String> namesSplit = wordsOfNames(lines.get(index));
            List<String> asWritten = wordsAsWritten(lines.get(index));
            for (OldTerm term : terms) {
                List<String> words = term.bannedIn() == BannedIn.EVERYWHERE ? namesSplit : asWritten;
                if (term.isIn(words)) {
                    findings.add(new Finding(relative, index + 1, kindOfLine.apply(index), term.term(),
                            term.writeInstead()));
                }
            }
        }
        return findings;
    }

    private static FindingKind markdownKind(String line, int index, int frontMatterEnd) {
        if (index > 0 && index < frontMatterEnd) {
            return FindingKind.OLD_TERM_FRONT_MATTER;
        }
        return HEADING.matcher(line).lookingAt() ? FindingKind.OLD_TERM_HEADING : FindingKind.OLD_TERM_PROSE;
    }

    // The line of the closing fence of a front matter that opens on the first line; 0 when there is none.
    private static int frontMatterEnd(List<String> lines) {
        if (lines.isEmpty() || !lines.getFirst().strip().equals(FRONT_MATTER_FENCE)) {
            return 0;
        }
        for (int index = 1; index < lines.size(); index++) {
            if (lines.get(index).strip().equals(FRONT_MATTER_FENCE)) {
                return index;
            }
        }
        return 0;
    }

    private static List<String> wordsOfNames(String text) {
        List<String> words = new ArrayList<>();
        Matcher name = NAME.matcher(text);
        while (name.find()) {
            PlainNamesCheck.words(name.group()).forEach(word -> words.add(word.toLowerCase(Locale.ROOT)));
        }
        return words;
    }

    private static List<String> wordsAsWritten(String text) {
        List<String> words = new ArrayList<>();
        Matcher word = WORD.matcher(text);
        while (word.find()) {
            words.add(word.group().toLowerCase(Locale.ROOT));
        }
        return words;
    }
}
