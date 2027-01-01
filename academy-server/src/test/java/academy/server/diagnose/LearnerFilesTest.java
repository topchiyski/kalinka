package academy.server.diagnose;

import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Exercise files go in only after a yes, only as .java files of the course's tests, and only within the caps. */
class LearnerFilesTest {

    static final String EXERCISES = BundleFixture.GRADE_NAME + "/exercises/" + BundleFixture.COURSE + "/";

    @TempDir
    Path folder;

    BundleFixture fixture;

    @BeforeEach
    void layout() throws IOException {
        fixture = new BundleFixture(folder);
        fixture.write(fixture.tests.resolve("lesson01").resolve("MyTest.java"), "class MyTest {}");
    }

    @Test
    @TestCase("SECURITY-27")
    void withNoTerminalTheAnswerIsNoAndNoExerciseFileGoesIn() throws IOException {
        int exit = fixture.command(Optional.empty()).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(exit).isEqualTo(DiagnoseCommand.EXIT_OK);
        assertThat(fixture.console).contains(LearnerQuestion.NO_TERMINAL);
        assertThat(exerciseEntries()).isEmpty();
    }

    @Test
    @TestCase("SECURITY-27")
    void anyAnswerButYesAddsNoExerciseFile() throws IOException {
        for (String answer : List.of("", "n", "no", "yes please", "ja")) {
            fixture.command(Optional.of(answer)).run(List.of(BundleKind.GRADE_FLAG));

            assertThat(exerciseEntries()).as("answer \"%s\"", answer).isEmpty();
            fixture.filesInDiagnostics().forEach(name -> delete(fixture.diagnostics().resolve(name)));
        }
    }

    @Test
    @TestCase("SECURITY-27")
    void yAndYesInAnyCaseAddTheExerciseFiles() throws IOException {
        for (String answer : List.of("y", "Y", "YES", " yes ")) {
            fixture.command(Optional.of(answer)).run(List.of(BundleKind.GRADE_FLAG));

            assertThat(exerciseEntries()).as("answer \"%s\"", answer)
                    .containsOnlyKeys(EXERCISES + "lesson01/MyTest.java");
            fixture.filesInDiagnostics().forEach(name -> delete(fixture.diagnostics().resolve(name)));
        }
    }

    @Test
    @TestCase("SECURITY-27")
    void aFileOver200KbIsLeftOutAndNamed() throws IOException {
        fixture.write(fixture.tests.resolve("Large.java"), "x".repeat((int) BundleContents.EXERCISE_FILE_CAP + 1));
        fixture.write(fixture.tests.resolve("Edge.java"), "x".repeat((int) BundleContents.EXERCISE_FILE_CAP));

        fixture.command(Optional.of("y")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(fixture.console).contains(BundleContents.SKIPPED_LARGE + "exercises/" + BundleFixture.COURSE
                + "/Large.java");
        assertThat(exerciseEntries()).containsOnlyKeys(EXERCISES + "Edge.java", EXERCISES + "lesson01/MyTest.java");
    }

    @Test
    @TestCase("SECURITY-27")
    void theFilesStopAt2MbAndTheRestAreNamed() throws IOException {
        String almostCap = "x".repeat((int) BundleContents.EXERCISE_FILE_CAP);
        for (int number = 10; number < 21; number++) {
            fixture.write(fixture.tests.resolve("Part" + number + ".java"), almostCap);
        }

        fixture.command(Optional.of("y")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(fixture.console).containsOnlyOnce(BundleContents.SKIPPED_FULL + "exercises/" + BundleFixture.COURSE
                + "/Part20.java");
        assertThat(exerciseEntries()).hasSize(11).containsKey(EXERCISES + "lesson01/MyTest.java")
                .doesNotContainKey(EXERCISES + "Part20.java");
    }

    @Test
    @TestCase("SECURITY-27")
    void theBuildFoldersOtherFilesAndSolutionsOfTheCourseStayOut() throws IOException {
        Path course = fixture.clone.resolve("courses").resolve(BundleFixture.COURSE);
        fixture.write(course.resolve("target").resolve("test-classes").resolve("Built.java"), "built");
        fixture.write(course.resolve("build").resolve("Built.java"), "built");
        fixture.write(course.resolve("src").resolve("solutions").resolve("java").resolve("Solution.java"), "solved");
        fixture.write(course.resolve(".idea").resolve("Workspace.java"), "ide");
        fixture.write(fixture.tests.resolve("notes.txt"), "notes");

        fixture.command(Optional.of("y")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(exerciseEntries()).containsOnlyKeys(EXERCISES + "lesson01/MyTest.java");
    }

    // Run from a real terminal, the question would wait for an answer: the time limit makes that a failure, not a
    // stall.
    @Test
    @Timeout(30)
    @TestCase("SECURITY-27")
    void theQuestionOnThisProcessHasNoTerminalSoItsAnswerIsNo() {
        List<String> shown = new ArrayList<>();

        boolean yes = LearnerQuestion.onTheTerminal().ask("Add them? [y/N]", shown::add);

        assertThat(yes).as("the answer without a terminal, which must be no").isFalse();
        assertThat(shown).containsExactly("Add them? [y/N]", LearnerQuestion.NO_TERMINAL);
    }

    private Map<String, String> exerciseEntries() throws IOException {
        Map<String, String> entries = new LinkedHashMap<>(fixture.zip(BundleFixture.GRADE_NAME + ".zip"));
        entries.keySet().removeIf(name -> !name.startsWith(EXERCISES));
        return entries;
    }

    private static void delete(Path file) {
        try {
            Files.delete(file);
        } catch (IOException undeletable) {
            throw new IllegalStateException("cannot delete " + file, undeletable);
        }
    }
}
