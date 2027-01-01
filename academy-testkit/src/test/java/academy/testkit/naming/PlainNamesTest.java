package academy.testkit.naming;

import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The plain names check on the public files of this repository, and on its breaking fixtures: one
 * fixture per kind of finding, each of which the check must report as that kind.
 */
class PlainNamesTest {

    static final Path LISTS = Path.of("academy-testkit", "src", "test", "resources", "plain-names");

    // The advice names the old form the fixtures hold; this public file may not hold the form itself.
    static final String SHELF_ADVICE = "the Shelf, or systemUnderTest in code";

    final Path root = RepoRoot.find();
    final PlainNamesCheck check =
            new PlainNamesCheck(PlainNamesLists.read(root.resolve(LISTS), root.resolve(WordList.PATH)));

    @Test
    @TestCase("TEST-CONDITION-CONTENT-26")
    void noPublicFileUsesAShortFormOffTheKeepList() {
        List<Finding> findings = check.findingsIn(root).stream()
                .filter(finding -> !finding.kind().fromTheWordList())
                .toList();

        assertThat(Finding.report(findings))
                .as("short forms in public files, by kind and text with counts, then each finding")
                .isEmpty();
    }

    // The old-term kinds have their own fixtures, proved by PlainWordsTest.
    @ParameterizedTest
    @TestCase("TEST-CONDITION-CONTENT-27")
    @EnumSource(value = FindingKind.class, mode = EnumSource.Mode.MATCH_NONE, names = {"OTHER_TEXT", "OLD_TERM_.*"})
    void eachBreakingFixtureIsReportedAsItsKind(FindingKind kind) {
        String fixture = PlainNamesCheck.FIXTURES + kind.fixtureFolder();

        List<Finding> findings = check.findingsInFolder(root, fixture);

        assertThat(findings).as("findings in the %s fixture %s", kind.label(), fixture)
                .isNotEmpty()
                .extracting(Finding::kind)
                .containsOnly(kind);
    }

    @Test
    void anIntegrityHashIsNotRead() {
        String fixture = PlainNamesCheck.FIXTURES + "integrity-hash";
        String file = fixture + "/integrity-hash.json";

        List<Finding> findings = check.findingsInFolder(root, fixture);

        assertThat(findings).as("the old form above the hash and the one after it on its line, none in the hash")
                .extracting(Finding::path, Finding::line, Finding::kind, Finding::advice)
                .containsExactly(
                        tuple(file, 2, FindingKind.OTHER_TEXT, SHELF_ADVICE),
                        tuple(file, 3, FindingKind.OTHER_TEXT, SHELF_ADVICE));
    }

    @Test
    void testOutputIsNotRead() {
        String fixture = PlainNamesCheck.FIXTURES + "test-output";

        List<Finding> findings = check.findingsInFolder(root, fixture);

        assertThat(findings).as("the old form in the note a person wrote, none in the three test output folders")
                .extracting(Finding::path, Finding::line, Finding::kind, Finding::advice)
                .containsExactly(tuple(fixture + "/written-notes.txt", 1, FindingKind.OTHER_TEXT, SHELF_ADVICE));
    }

    @Test
    void aNameIsSplitIntoWordsAtCamelCaseAndUnderscores() {
        List<String> words = PlainNamesCheck.words("HTTPServerFor_API1_Lesson01IDs");

        assertThat(words).as("the words of HTTPServerFor_API1_Lesson01IDs")
                .containsExactly("HTTP", "Server", "For", "API1", "Lesson01", "IDs");
    }
}
