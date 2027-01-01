package academy.restassured.content;

import academy.restassured.content.ScaffoldRunner.Outcome;
import academy.restassured.content.ScaffoldRunner.Scaffold;
import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

/**
 * Each exercise scaffold as shipped compiles, runs and fails with its guiding message, never with a
 * compile or setup error (docs/testing/test-design/content-and-lessons.md#planted-bug-proofs).
 * The scaffolds run in a nested launcher that records nothing, and only where nothing can be
 * recorded or reset: the academy home under target/ and no server on localhost:8080.
 */
class ScaffoldCompilesTest {

    static final int SERVER_PORT = 8080;
    static final String SERVER_ANSWERS = "A server answers on localhost:8080. Stop it and run the content build "
            + "again. This check never touches a running server.";
    static final String KNOWN = "courses/api-rest-assured/src/content/resources/known-scaffold-findings.txt";
    static final String FIXTURES = "academy.restassured.content.fixtures.";

    @BeforeAll
    static void runOnlyWhereNothingCanBeRecordedOrReset() {
        assertThat(ScaffoldRunner.isUnderTarget(home())).as(() -> "academy.home is " + home()
                + "; the scaffold check runs only in the content profile, with the home under target/.").isTrue();
        assertThat(ScaffoldRunner.somethingAnswersOn(SERVER_PORT)).as(SERVER_ANSWERS).isFalse();
    }

    @Nested
    class Guards {

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void aHomeOutsideTargetIsRefused(@TempDir Path elsewhere) {
            assertThat(ScaffoldRunner.isUnderTarget(elsewhere)).as("a home outside target/").isFalse();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void aServerOnThePortIsSeen() throws IOException {
            try (ServerSocket server = new ServerSocket(0)) {
                assertThat(ScaffoldRunner.somethingAnswersOn(server.getLocalPort()))
                        .as("a server listens on port " + server.getLocalPort()).isTrue();
            }
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void aProgressFileThatGrowsIsSeen(@TempDir Path elsewhere) throws IOException {
            Path events = Files.writeString(elsewhere.resolve("events.jsonl"), "{}\n");
            ProgressSnapshot before = ProgressSnapshot.of(elsewhere);

            Files.writeString(events, "{}\n", StandardOpenOption.APPEND);

            assertThat(ProgressSnapshot.of(elsewhere)).as("the event log after one more line").isNotEqualTo(before);
        }
    }

    @Nested
    class Fixtures {

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void aScaffoldThatFailsThroughItsOwnFailNamingItsExerciseIsGuiding() {
            assertThat(ScaffoldRunner.run(fixture("GuidingMessageScaffold"))).isEqualTo(Outcome.GUIDING);
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void aScaffoldWhoseMessageNamesNoExerciseIsReported() {
            assertThat(ScaffoldRunner.run(fixture("WrongMessageScaffold"))).isEqualTo(Outcome.WRONG_MESSAGE);
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void aScaffoldWhoseSetupBreaksIsReported() {
            assertThat(ScaffoldRunner.run(fixture("SetupErrorScaffold"))).isEqualTo(Outcome.SETUP_ERROR);
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void aScaffoldThatPassesIsReported() {
            assertThat(ScaffoldRunner.run(fixture("PassingScaffold"))).isEqualTo(Outcome.PASSED);
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void aScaffoldClassThatDoesNotExistIsReported() {
            assertThat(ScaffoldRunner.run(fixture("NoSuchScaffold"))).isEqualTo(Outcome.NOT_FOUND);
        }

        private static Scaffold fixture(String simpleName) {
            return new Scaffold("rest-assured/01-first-request/exercise-1", FIXTURES + simpleName, "scaffold",
                    selectClass(FIXTURES + simpleName));
        }
    }

    @Nested
    class RealScaffolds {

        static ProgressSnapshot before;
        static Set<String> findings;
        static ProgressSnapshot after;

        @BeforeAll
        static void runEveryExerciseScaffold() {
            before = ProgressSnapshot.of(home());
            findings = new LinkedHashSet<>();
            for (Scaffold scaffold : ScaffoldRunner.lessonScaffolds()) {
                Outcome outcome = ScaffoldRunner.run(scaffold);
                if (outcome != Outcome.GUIDING) {
                    findings.add(scaffold.exercise() + " " + outcome.name().toLowerCase(Locale.ROOT).replace('_', '-'));
                }
            }
            after = ProgressSnapshot.of(home());
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void everyScaffoldFailsWithItsGuidingMessageBesidesTheKnownFindings() {
            Set<String> unknown = new LinkedHashSet<>(findings);
            unknown.removeAll(known());

            assertThat(unknown).as("scaffolds that do not fail with their guiding message").isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void everyKnownScaffoldFindingIsStillReported() {
            Set<String> stale = new LinkedHashSet<>(known());
            stale.removeAll(findings);

            assertThat(stale).as("lines of " + KNOWN + " whose finding is gone: delete them").isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-10")
        void runningTheScaffoldsRecordsNoProgress() {
            assertThat(after).as("the event log in " + home() + " after the scaffold runs").isEqualTo(before);
        }

        private static Set<String> known() {
            Set<String> known = new LinkedHashSet<>();
            for (String line : readLines(RepoRoot.find().resolve(KNOWN))) {
                String[] words = line.strip().split("\\s+");
                if (!line.isBlank() && !line.startsWith("#") && words.length >= 3) {
                    known.add(words[1] + " " + words[2]);
                }
            }
            return known;
        }
    }

    private static Path home() {
        return Path.of(System.getProperty("academy.home", ""));
    }

    private static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read " + file, unreadable);
        }
    }
}
