package academy.testkit.naming;

import java.util.EnumSet;
import java.util.Set;

/**
 * Where in a public file the plain names check found a short form or an old term, and the folder of
 * its breaking fixture.
 */
enum FindingKind {
    FILE_NAME("file name", "file-name"),
    IDENTIFIER("identifier part", "identifier-part"),
    CONSTANT("constant part", "constant-part"),
    PROSE_ACRONYM("prose acronym", "prose-acronym"),
    PROSE_SHORT_FORM("lowercase short form", "lowercase-short-form"),
    CODE_SPAN("code span", "code-span"),
    OTHER_TEXT("other text", ""),
    OLD_TERM_FILE_NAME("old term in a file name", "old-term-file-name"),
    OLD_TERM_IDENTIFIER("old term in an identifier", "old-term-identifier"),
    OLD_TERM_PROSE("old term in prose", "old-term-prose"),
    OLD_TERM_HEADING("old term in a heading", "old-term-heading"),
    OLD_TERM_FRONT_MATTER("old term in a front-matter key", "old-term-front-matter"),
    OLD_TERM_OTHER_TEXT("old term in other text, such as a JSON key", "old-term-json-key");

    private static final Set<FindingKind> FROM_THE_WORD_LIST = EnumSet.range(OLD_TERM_FILE_NAME, OLD_TERM_OTHER_TEXT);

    private final String label;
    private final String fixtureFolder;

    FindingKind(String label, String fixtureFolder) {
        this.label = label;
        this.fixtureFolder = fixtureFolder;
    }

    String label() {
        return label;
    }

    /** The folder under the fixtures folder that holds this kind's breaking fixture; empty when it has none. */
    String fixtureFolder() {
        return fixtureFolder;
    }

    /** True for an old term of the word list; false for a short form, which the keep list governs. */
    boolean fromTheWordList() {
        return FROM_THE_WORD_LIST.contains(this);
    }
}
