package academy.testkit;

import academy.testkit.DocsChecker.Finding;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Documentation checks (docs/testing/test-architecture.md#documentation-checks) and the
 * traceability rules (docs/testing/traceability-matrix.md#how-this-matrix-is-verified).
 * {@link RealDocuments} runs them on this repository; {@link Rules} proves each check fails when
 * its fixture is broken.
 */
class DocsConsistencyTest {

    static final String PENDING = "academy-testkit/src/test/resources/pending-test-ids.txt";
    static final String KNOWN_GAPS = "academy-testkit/src/test/resources/known-doc-gaps.txt";
    static final String FIXTURE = "academy-testkit/src/test/resources/docs-fixtures/good";

    @Nested
    class RealDocuments {

        final Path root = RepoRoot.find();
        final DocsChecker checker = new DocsChecker(root,
                Ledger.read(root.resolve(PENDING)), Ledger.read(root.resolve(KNOWN_GAPS)));

        @Test
        void rule1_everyCitedIdIsDefinedAndEveryDefinedIdIsCited() {
            assertThat(checker.rule1()).as("rule 1 findings").isEmpty();
        }

        @Test
        void rule2_everyMustRequirementHasATestCondition() {
            assertThat(checker.rule2()).as("rule 2 findings").isEmpty();
        }

        @Test
        void rule3_everyNamedTestClassFileOrJobExistsOrIsPending() {
            assertThat(checker.rule3()).as("rule 3 findings").isEmpty();
        }

        @Test
        void rule4_everyAutomatedIdIsInADisplayNameOrIsPending() {
            assertThat(checker.rule4()).as("rule 4 findings").isEmpty();
        }

        @Test
        void everyTestingDocumentHasAVersionLine() {
            assertThat(checker.versionLines()).as("version line findings").isEmpty();
        }

        @Test
        void pendingLedgerOnlyShrinks() {
            assertThat(checker.pendingLedger()).as("pending ledger findings").isEmpty();
        }

        @Test
        void knownDocGapsAreStillGaps() {
            assertThat(checker.staleKnownGaps()).as("known-doc-gaps findings").isEmpty();
        }
    }

    @Nested
    class Rules {

        @TempDir
        Path repo;

        @BeforeEach
        void copyGoodFixture() throws IOException {
            Path source = RepoRoot.find().resolve(FIXTURE);
            try (Stream<Path> walk = Files.walk(source)) {
                walk.forEach(path -> copy(path, repo.resolve(source.relativize(path).toString())));
            }
        }

        DocsChecker checker() {
            return checker(Ledger.empty());
        }

        DocsChecker checker(Ledger gaps) {
            return new DocsChecker(repo, Ledger.read(repo.resolve("pending.txt")), gaps);
        }

        @Test
        void goodFixturePassesEveryCheck() {
            assertThat(checker().all()).isEmpty();
        }

        @Test
        void rule1_failsWhenACitedIdIsNotDefined() {
            replace("docs/testing/test-design/spec-a.md",
                    "| TEST-CONDITION-ALPHA-03 | Manual condition | A person checks it | manual |\n", "");

            assertThat(checker().rule1()).extracting(Finding::key).containsExactly("TEST-CONDITION-ALPHA-03");
        }

        @Test
        void rule1_failsWhenADefinedIdIsNotCited() {
            replace("docs/testing/test-design/spec-a.md", "| JOURNEY-01 |",
                    "| TEST-CONDITION-ALPHA-04 | Extra | Passes | manual |\n| JOURNEY-01 |");

            assertThat(checker().rule1()).extracting(Finding::key).containsExactly("TEST-CONDITION-ALPHA-04");
        }

        @Test
        void rule1_expandsRangesInTheMatrix() {
            replace("docs/testing/traceability-matrix.md", "TEST-CONDITION-ALPHA-01 to TEST-CONDITION-ALPHA-03",
                    "TEST-CONDITION-ALPHA-01, TEST-CONDITION-ALPHA-03");

            assertThat(checker().rule1()).extracting(Finding::key).containsExactly("TEST-CONDITION-ALPHA-02");
        }

        @Test
        void rule1_knownGapSuppressesTheFindingAndAStaleGapFails() throws IOException {
            replace("docs/testing/test-design/spec-a.md",
                    "| TEST-CONDITION-ALPHA-03 | Manual condition | A person checks it | manual |\n", "");
            Path gaps = repo.resolve("gaps.txt");
            Files.writeString(gaps, "rule1 TEST-CONDITION-ALPHA-03 cited but not defined\n"
                    + "rule1 TEST-CONDITION-ALPHA-01 not a gap at all\n");

            DocsChecker withGaps = checker(Ledger.read(gaps));

            assertThat(withGaps.rule1()).isEmpty();
            assertThat(withGaps.staleKnownGaps()).extracting(Finding::key).containsExactly("TEST-CONDITION-ALPHA-01");
        }

        @Test
        void rule2_failsWhenAMustRequirementHasNoTestCondition() {
            replace("docs/design/technical-design.md", "| FUNCTIONAL-REQUIREMENT-2 | A should requirement | Should |",
                    "| FUNCTIONAL-REQUIREMENT-2 | A should requirement | Must |");

            assertThat(checker().rule2()).extracting(Finding::key).containsExactly("FUNCTIONAL-REQUIREMENT-2");
        }

        @Test
        void rule3_failsWhenANamedClassIsMissing() throws IOException {
            Files.delete(repo.resolve("src/AlphaTest.java"));

            assertThat(checker().rule3()).extracting(Finding::key).containsExactly("AlphaTest");
        }

        @Test
        void rule3_failsWhenANamedWorkflowJobIsMissing() {
            replace(".github/workflows/ci.yml", "  build:", "  compile:");

            assertThat(checker().rule3()).extracting(Finding::key).containsExactly("ci/build");
        }

        @Test
        void rule4_failsWhenAnAutomatedIdIsInNoDisplayName() {
            replace("src/AlphaTest.java", "    @TestCase(\"TEST-CONDITION-ALPHA-01\")\n", "");

            assertThat(checker().rule4()).extracting(Finding::key).containsExactly("TEST-CONDITION-ALPHA-01");
        }

        @Test
        void rule4_failsWhenATestCaseIdIsDefinedNowhere() {
            replace("src/AlphaTest.java", "    void first()",
                    "    @TestCase(\"TEST-CONDITION-OMEGA-01\")\n    void second() {\n    }\n\n    void first()");

            assertThat(checker().rule4()).extracting(Finding::key).containsExactly("TEST-CONDITION-OMEGA-01");
        }

        @Test
        void rule4_ignoresTestCaseExamplesInComments() {
            replace("src/AlphaTest.java", "class AlphaTest {",
                    "/** Example: {@code @TestCase(\"TEST-CONDITION-OMEGA-02\")}. */\nclass AlphaTest {");

            assertThat(checker().rule4()).isEmpty();
        }

        @Test
        void rule4_ignoresTestCaseIdsInsideANestedClone() throws IOException {
            Path nestedClone = Files.createDirectories(repo.resolve("nested-clone"));
            Files.createDirectories(nestedClone.resolve(".git"));
            Files.writeString(nestedClone.resolve("OmegaTest.java"),
                    "class OmegaTest {\n    @TestCase(\"TEST-CONDITION-OMEGA-03\")\n    void first() {\n    }\n}\n");

            assertThat(checker().rule4())
                    .as("a folder with its own .git is another repository, so its @TestCase IDs are not read")
                    .isEmpty();
        }

        @Test
        void versionLine_failsWhenMissing() {
            replace("docs/testing/test-design/spec-a.md", "*Version 1.0 · last reviewed 2026-11-16*\n", "");

            assertThat(checker().versionLines()).extracting(Finding::key).containsExactly("docs/testing/test-design/spec-a.md");
        }

        @Test
        void ratchet_failsWhenAPendingIdIsImplemented() {
            replace("src/AlphaTest.java", "    void first()",
                    "    @TestCase(\"TEST-CONDITION-ALPHA-02\")\n    void second() {\n    }\n\n    void first()");

            assertThat(checker().pendingLedger()).extracting(Finding::rule, Finding::key)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("ratchet", "TEST-CONDITION-ALPHA-02"));
        }

        @Test
        void ratchet_failsWhenAPendingClassExists() throws IOException {
            Files.writeString(repo.resolve("src/GammaTest.java"), "class GammaTest {\n}\n");

            assertThat(checker().pendingLedger()).extracting(Finding::rule, Finding::key)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("ratchet", "GammaTest"));
        }

        @Test
        void ratchet_failsWhenTheArchUnitSwitchIsTurnedOn() {
            replace("academy-core/src/test/resources/archunit.properties", "=false", "=true");

            assertThat(checker().pendingLedger()).extracting(Finding::rule, Finding::key)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("ratchet", DocsChecker.ARCHUNIT_RATCHET));
        }

        @Test
        void ledger_rejectsUnknownEntriesPastStepsAndDuplicates() {
            replace("pending.txt", "GammaTest S10\n",
                    "GammaTest S10\nGammaTest S11\nBetaTest S10\nTEST-CONDITION-OMEGA-09 S10\nJOURNEY-01x S05\n");
            replace("pending.txt", "JOURNEY-01 S18", "JOURNEY-01 S05");

            assertThat(checker().pendingLedger()).extracting(Finding::key)
                    .containsExactlyInAnyOrder("GammaTest", "BetaTest", "TEST-CONDITION-OMEGA-09",
                            "JOURNEY-01x", "JOURNEY-01x", "JOURNEY-01");
        }

        @Test
        void ledger_rejectsAnEntryForTheCurrentStep() {
            replace("pending.txt", "JOURNEY-01 S18", "JOURNEY-01 S%02d".formatted(DocsChecker.CURRENT_STEP));

            assertThat(checker().pendingLedger()).extracting(Finding::key).containsExactly("JOURNEY-01");
            assertThat(checker().pendingLedger().getFirst().message())
                    .contains("needs a step after S%02d".formatted(DocsChecker.CURRENT_STEP));
        }

        private void replace(String file, String from, String to) {
            Path path = repo.resolve(file);
            try {
                String text = Files.readString(path).replace("\r\n", "\n");
                assertThat(text).as("fixture %s contains the text to replace", file).contains(from);
                Files.writeString(path, text.replace(from, to));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }

        private static void copy(Path from, Path to) {
            try {
                if (Files.isDirectory(from)) {
                    Files.createDirectories(to);
                } else {
                    Files.copy(from, to);
                }
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }

    static List<String> keys(List<Finding> findings) {
        return findings.stream().map(Finding::key).toList();
    }
}
