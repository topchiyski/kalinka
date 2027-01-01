package academy.testkit.naming;

import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The word list's check on the public files of this repository, and on its breaking fixtures: one
 * fixture per place an old term can stand, and two word lists the check must refuse.
 */
class PlainWordsTest {

    static final String WORD_LISTS = PlainNamesCheck.FIXTURES + "word-lists/";

    final Path root = RepoRoot.find();
    final PlainNamesLists lists =
            PlainNamesLists.read(root.resolve(PlainNamesTest.LISTS), root.resolve(WordList.PATH));
    final PlainNamesCheck check = new PlainNamesCheck(lists);

    @Test
    @TestCase("TEST-CONDITION-CONTENT-28")
    void noPublicFileUsesAnOldTermOfTheWordList() {
        List<Finding> findings = check.findingsIn(root).stream()
                .filter(finding -> finding.kind().fromTheWordList())
                .toList();

        assertThat(Finding.report(findings))
                .as("old terms in public files, by kind and text with counts, then each finding")
                .isEmpty();
    }

    @ParameterizedTest
    @TestCase("TEST-CONDITION-CONTENT-29")
    @EnumSource(value = FindingKind.class, mode = EnumSource.Mode.MATCH_ANY, names = "OLD_TERM_.*")
    void eachBreakingFixtureIsReportedAsItsKind(FindingKind kind) {
        String fixture = PlainNamesCheck.FIXTURES + kind.fixtureFolder();

        List<Finding> findings = check.findingsInFolder(root, fixture);

        assertThat(findings).as("findings in the %s fixture %s", kind.label(), fixture)
                .isNotEmpty()
                .extracting(Finding::kind)
                .containsOnly(kind);
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-29")
    void aWordListThatHoldsATermOfTheKeepListIsRefused() {
        Path wordList = root.resolve(WORD_LISTS + "term-on-the-keep-list.md");

        assertThatThrownBy(() -> WordList.read(wordList, lists.keepListTerms()))
                .as("reading %s, whose row holds a short form and its full form from the keep list", wordList)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("term-on-the-keep-list.md:5")
                .hasMessageContaining("keep list");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-29")
    void aWordListWhoseWordIsARunOfCapitalsIsRefused() {
        Path wordList = root.resolve(WORD_LISTS + "capital-run-word.md");

        assertThatThrownBy(() -> WordList.read(wordList, lists.keepListTerms()))
                .as("reading %s, whose word is a run of capitals", wordList)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("capital-run-word.md:5")
                .hasMessageContaining("run of capitals");
    }

    @Test
    void anOldTermIsFoundAsItsWordsInARow() {
        OldTerm term = OldTerm.of("blue moon", "rare event", BannedIn.EVERYWHERE);

        assertThat(term.isIn(List.of("once", "in", "a", "blue", "moon"))).as("blue moon in its words").isTrue();
    }

    @Test
    void anOldTermIsFoundJoinedIntoOneWord() {
        OldTerm term = OldTerm.of("blue moon", "rare event", BannedIn.EVERYWHERE);

        assertThat(term.isIn(List.of("bluemoon", "count"))).as("blue moon joined into one word").isTrue();
    }

    @Test
    void theLastWordOfAnOldTermMayBePlural() {
        OldTerm term = OldTerm.of("blue moon", "rare event", BannedIn.EVERYWHERE);

        assertThat(term.isIn(List.of("two", "blue", "moons"))).as("blue moons, the plural").isTrue();
    }

    @Test
    void anOldTermIsNotFoundInAnotherOrderOrInsideALongerWord() {
        OldTerm term = OldTerm.of("blue moon", "rare event", BannedIn.EVERYWHERE);

        assertThat(term.isIn(List.of("moon", "blue", "deepblue", "moonlight")))
                .as("moon blue, deepblue and moonlight do not hold blue moon").isFalse();
    }

    @Test
    void twoIdentifiersSideBySideAreNotOnePhrase() {
        OldTerms terms = new OldTerms(List.of(OldTerm.of("blue moon", "rare event", BannedIn.EVERYWHERE)));

        List<Finding> findings = terms.inFile("Sky.java", List.of("int blue = moon; int blueMoon = 1;"));

        assertThat(findings).extracting(Finding::kind).as("blue = moon is two names; blueMoon is one")
                .containsExactly(FindingKind.OLD_TERM_IDENTIFIER);
    }

    @Test
    void theRealWordListNamesEachOldTermOnce() {
        List<OldTerm> terms = lists.oldTerms();

        assertThat(terms).extracting(OldTerm::term).as("the old terms of %s", WordList.PATH)
                .isNotEmpty()
                .doesNotHaveDuplicates();
    }

    @Test
    void theRealWordListUsesBothScopes() {
        List<OldTerm> terms = lists.oldTerms();

        assertThat(Set.copyOf(terms.stream().map(OldTerm::bannedIn).toList()))
                .as("the scopes the rows of %s use", WordList.PATH)
                .containsExactlyInAnyOrder(BannedIn.EVERYWHERE, BannedIn.PROSE);
    }
}
