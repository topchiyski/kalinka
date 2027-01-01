package academy.server.page;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

/**
 * The exercise locator: it finds where the learner writes an exercise's test by reading the course's own test files,
 * only inside the course folder, and answers with a path inside that folder, never an absolute one.
 */
class ExerciseLocatorTest {

    private static final String EXERCISE = "rest-assured/01-first-request/exercise-1";
    private static final String SECOND_EXERCISE = "rest-assured/01-first-request/exercise-2";
    private static final String FILE = "src/test/java/academy/restassured/lesson01/FirstRequestExerciseTest.java";
    private static final List<String> EXERCISE_FILE = List.of(
            "package academy.restassured.lesson01;",
            "",
            "class FirstRequestExerciseTest {",
            "",
            "    @Test",
            "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
            "    void unknownBookReturns404(RequestSpecification systemUnderTest) {",
            "        // Prediction for lesson 01: name three wrong answers.",
            "        // 1.",
            "",
            "        // TODO: write the test for the requirement above.",
            "        fail(\"Not written yet\");",
            "    }",
            "}");

    @TempDir
    Path course;

    /** The one file that holds the exercise's @Lesson line gives its place: path, name and the TODO line. */
    @Test
    void theOneFileWithTheLessonLineGivesThePlace() throws IOException {
        write(FILE, EXERCISE_FILE, "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE));

        assertThat(places).as("the exercise's place, read from the course's test file")
                .containsEntry(EXERCISE, new ExercisePlace(EXERCISE, FILE, "FirstRequestExerciseTest.java", 11,
                        OptionalInt.of(8)));
    }

    /** The prediction line is the first prediction comment between the @Lesson line and the TODO. */
    @Test
    void thePredictionLineIsTheFirstPredictionCommentAboveTheTodo() throws IOException {
        write(FILE, List.of(
                "class FirstRequestExerciseTest {",
                "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
                "    void test() {",
                "        // Prediction for lesson 01: the first one.",
                "        // Prediction for lesson 01: a second one.",
                "        // TODO: write the test.",
                "        // Prediction after the TODO is not the prediction.",
                "    }",
                "}"), "\n");

        ExercisePlace place = ExerciseLocator.find(course, List.of(EXERCISE)).get(EXERCISE);

        assertThat(place.predictionLine()).as("the first prediction comment, above the TODO").hasValue(4);
    }

    /** A file with no prediction comment gives no prediction line. */
    @Test
    void aFileWithNoPredictionCommentGivesNoPredictionLine() throws IOException {
        write(FILE, List.of(
                "class FirstRequestExerciseTest {",
                "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
                "    void test() {",
                "        // Table of test cases: nothing reads it.",
                "        // TODO: write the test.",
                "    }",
                "}"), "\n");

        ExercisePlace place = ExerciseLocator.find(course, List.of(EXERCISE)).get(EXERCISE);

        assertThat(place.line()).as("control: the TODO line was found").isEqualTo(5);
        assertThat(place.predictionLine()).as("no line starts with the prediction comment").isEmpty();
    }

    /** With no TODO in its method, the place is the @Lesson line itself; a TODO in the next method is not taken. */
    @Test
    void withNoTodoInItsMethodThePlaceIsTheLessonLine() throws IOException {
        write(FILE, List.of(
                "class OrdersFinalProjectTest {",
                "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
                "    void pricing() {",
                "        fail(\"Not written yet\");",
                "    }",
                "",
                "    @Lesson(\"rest-assured/01-first-request/exercise-2\")",
                "    void stock() {",
                "        // TODO: write the test.",
                "    }",
                "}"), "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE, SECOND_EXERCISE));

        assertThat(places.get(EXERCISE).line()).as("no TODO before the method's closing brace: the @Lesson line")
                .isEqualTo(2);
    }

    /** With no TODO in its method, a prediction comment inside the method is still its prediction line. */
    @Test
    void withNoTodoInItsMethodItsPredictionCommentIsStillFound() throws IOException {
        write(FILE, List.of(
                "class OrdersFinalProjectTest {",
                "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
                "    void pricing() {",
                "        // Prediction: the price is checked.",
                "        fail(\"Not written yet\");",
                "    }",
                "}"), "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE));

        assertThat(places.get(EXERCISE).predictionLine()).as("the comment inside the method, with no TODO after it")
                .hasValue(4);
    }

    /** A prediction comment in the next method is not read as this method's prediction. */
    @Test
    void aPredictionCommentInTheNextMethodIsNotThisMethodsPrediction() throws IOException {
        write(FILE, List.of(
                "class OrdersFinalProjectTest {",
                "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
                "    void pricing() {",
                "        fail(\"Not written yet\");",
                "    }",
                "",
                "    @Lesson(\"rest-assured/01-first-request/exercise-2\")",
                "    void stock() {",
                "        // Prediction for the second exercise.",
                "        // TODO: write the test.",
                "    }",
                "}"), "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE, SECOND_EXERCISE));

        assertThat(places.get(EXERCISE).predictionLine()).as("the search stops at the method's closing brace")
                .isEmpty();
    }

    /** Two exercises in one file each get the TODO line of their own method. */
    @Test
    void twoExercisesInOneFileEachGetTheirOwnTodoLine() throws IOException {
        write(FILE, List.of(
                "class OrdersFinalProjectTest {",
                "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
                "    void pricing() {",
                "        // TODO: write the first test.",
                "    }",
                "",
                "    @Lesson(\"rest-assured/01-first-request/exercise-2\")",
                "    void stock() {",
                "        // TODO: write the second test.",
                "    }",
                "}"), "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE, SECOND_EXERCISE));

        assertThat(places).extractingByKeys(EXERCISE, SECOND_EXERCISE).extracting(ExercisePlace::line)
                .as("each exercise's place is the TODO in its own method").containsExactly(4, 9);
    }

    /** The closing brace of a block inside the method does not end the method: its TODO after the block is found. */
    @Test
    void theClosingBraceOfABlockInsideTheMethodDoesNotEndIt() throws IOException {
        write(FILE, List.of(
                "class FirstRequestExerciseTest {",
                "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
                "    void test() {",
                "        for (String path : paths) {",
                "            given().get(path);",
                "        }",
                "        // TODO: write the test.",
                "    }",
                "}"), "\n");

        ExercisePlace place = ExerciseLocator.find(course, List.of(EXERCISE)).get(EXERCISE);

        assertThat(place.line()).as("the TODO after the loop, inside the same method").isEqualTo(7);
    }

    /** The previous method's closing brace, right above the @Lesson line, does not end this method. */
    @Test
    void thePreviousMethodsClosingBraceDoesNotEndThisMethod() throws IOException {
        write(FILE, List.of(
                "class FirstRequestExerciseTest {",
                "    void helper() {",
                "    }",
                "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
                "    void test() {",
                "        // TODO: write the test.",
                "    }",
                "}"), "\n");

        ExercisePlace place = ExerciseLocator.find(course, List.of(EXERCISE)).get(EXERCISE);

        assertThat(place.line()).as("the method is read from the line after the @Lesson line").isEqualTo(6);
    }

    /** A "TODO" in a data row before the @Lesson line, or in text, is not the line to start at. */
    @Test
    void aTodoThatIsNotATodoCommentInTheMethodIsNotTaken() throws IOException {
        write(FILE, List.of(
                "class BoundaryExerciseTest {",
                "    static Stream<Arguments> titles() {",
                "        return Stream.of(",
                "                arguments(\"TODO replace this row\", \"TODO\")",
                "        );",
                "    }",
                "",
                "    @Lesson(\"rest-assured/01-first-request/exercise-1\")",
                "    void titleLengthRule(String label) {",
                "        fail(\"TODO\");",
                "        // TODO: write the test.",
                "    }",
                "}"), "\n");

        ExercisePlace place = ExerciseLocator.find(course, List.of(EXERCISE)).get(EXERCISE);

        assertThat(place.line()).as("the TODO comment inside the method, not the data row or the text")
                .isEqualTo(11);
    }

    /** CRLF and LF line ends give the same place. */
    @Test
    void crlfAndLfLineEndsGiveTheSamePlace() throws IOException {
        write(FILE, EXERCISE_FILE, "\r\n");

        ExercisePlace place = ExerciseLocator.find(course, List.of(EXERCISE)).get(EXERCISE);

        assertThat(place.line()).as("the TODO line of a file with CRLF line ends, as with LF").isEqualTo(11);
        assertThat(place.predictionLine()).as("the prediction line, as with LF").hasValue(8);
    }

    /** Two files that hold the same @Lesson line give no place: the locator never guesses. */
    @Test
    void twoFilesWithTheSameLessonLineGiveNoPlace() throws IOException {
        write(FILE, EXERCISE_FILE, "\n");
        write("src/test/java/academy/restassured/lesson01/CopyOfTheExerciseTest.java", EXERCISE_FILE, "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE));

        assertThat(places).as("two files name the exercise, so it has no single place").isEmpty();
    }

    /** A file under a target folder is skipped, so the place is the source file's. */
    @Test
    void aFileUnderATargetFolderIsSkipped() throws IOException {
        write(FILE, EXERCISE_FILE, "\n");
        write("src/test/java/target/FirstRequestExerciseTest.java", EXERCISE_FILE, "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE));

        assertThat(places.get(EXERCISE).path()).as("the build folder's copy is not a second file").isEqualTo(FILE);
    }

    /** A file in a folder whose name starts with a dot is skipped, as the Open in IDE checks refuse it. */
    @Test
    void aFileInAFolderStartingWithADotIsSkipped() throws IOException {
        write("src/test/java/.hidden/FirstRequestExerciseTest.java", EXERCISE_FILE, "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE));

        assertThat(places).as("a file the IDE would never be asked to open has no place").isEmpty();
    }

    /** Only Java files are read. */
    @Test
    void onlyJavaFilesAreRead() throws IOException {
        write("src/test/java/academy/restassured/lesson01/notes.md", EXERCISE_FILE, "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE));

        assertThat(places).as("a Markdown file that holds the @Lesson line is not a test file").isEmpty();
    }

    /** A link from the course folder to a file outside it is skipped. */
    @Test
    void aLinkOutOfTheCourseFolderIsSkipped(@TempDir Path outside) throws IOException {
        Path real = outside.resolve("FirstRequestExerciseTest.java");
        Files.write(real, EXERCISE_FILE, StandardCharsets.UTF_8);
        Path link = course.resolve(FILE);
        Files.createDirectories(link.getParent());
        assumeThat(madeLink(link, real))
                .as("this system makes no symbolic link for this user (Windows asks for a right), so the case cannot run")
                .isTrue();

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE));

        assertThat(places).as("the file's real path lies outside the course folder").isEmpty();
    }

    /** A test file that is not UTF-8 cannot be read, so no exercise gets a place it might also name. */
    @Test
    void aFileThatCannotBeReadGivesNoPlace() throws IOException {
        write(FILE, EXERCISE_FILE, "\n");
        Path broken = course.resolve("src/test/java/academy/restassured/lesson01/BrokenTest.java");
        Files.write(broken, new byte[] {(byte) 0xC3, (byte) 0x28, '\n'});

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE));

        assertThat(places).as("a file that could hold a second @Lesson line was not read").isEmpty();
    }

    /** An exercise that no file names has no place. */
    @Test
    void anExerciseThatNoFileNamesHasNoPlace() throws IOException {
        write(FILE, EXERCISE_FILE, "\n");

        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(SECOND_EXERCISE));

        assertThat(places).as("exercise 2 is named by no @Lesson line").isEmpty();
    }

    /** A course folder with no test sources gives no place. */
    @Test
    void aCourseFolderWithNoTestSourcesGivesNoPlace() {
        Map<String, ExercisePlace> places = ExerciseLocator.find(course, List.of(EXERCISE));

        assertThat(places).as("no src/test/java folder to read").isEmpty();
    }

    /** A course folder with a Cyrillic name is read like any other. */
    @Test
    void aCourseFolderWithACyrillicNameIsRead() throws IOException {
        Path cyrillic = course.resolve("курс");
        Files.createDirectories(cyrillic.resolve("src/test/java/урок"));
        Files.write(cyrillic.resolve("src/test/java/урок/FirstRequestExerciseTest.java"), EXERCISE_FILE,
                StandardCharsets.UTF_8);

        Map<String, ExercisePlace> places = ExerciseLocator.find(cyrillic, List.of(EXERCISE));

        assertThat(places.get(EXERCISE).path()).as("the path inside a Cyrillic course folder, its parts joined by /")
                .isEqualTo("src/test/java/урок/FirstRequestExerciseTest.java");
    }

    /** The answer holds the path inside the course folder only, never an absolute path. */
    @Test
    void theAnswerHoldsNoAbsolutePath() throws IOException {
        write(FILE, EXERCISE_FILE, "\n");

        ExercisePlace place = ExerciseLocator.find(course, List.of(EXERCISE)).get(EXERCISE);

        assertThat(Path.of(place.path()).isAbsolute()).as("the path %s is relative", place.path()).isFalse();
        assertThat(place.toString()).as("nothing in the answer names the course folder's own path")
                .doesNotContain(course.toString()).doesNotContain(course.toRealPath().toString());
    }

    private void write(String relativePath, List<String> lines, String lineEnd) throws IOException {
        Path file = course.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join(lineEnd, lines) + lineEnd, StandardCharsets.UTF_8);
    }

    private static boolean madeLink(Path link, Path target) {
        try {
            Files.createSymbolicLink(link, target);
            return true;
        } catch (IOException | UnsupportedOperationException refused) {
            // The system or the user's rights refuse a link: the case is skipped, with its reason.
            return false;
        }
    }
}
