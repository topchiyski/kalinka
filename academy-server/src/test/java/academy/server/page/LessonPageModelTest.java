package academy.server.page;

import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.page.LessonPageModel.ExerciseOnPage;
import academy.server.page.LessonsModel.State;
import academy.server.progress.Catch;
import academy.server.progress.ItemSummary;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A lesson page's model (screen contract spec TEST-CONDITION-CONTRACT-10): the title and the claim word for word, the
 * pointer to the prediction in the learner's test file, and each exercise with its state and its place. The copy line,
 * file name:line, is the first part of the Open in IDE outcome (TEST-CONDITION-CONTRACT-12). The lesson page's half of
 * that condition is built; it stays pending until Results shows the same outcome.
 */
class LessonPageModelTest {

    private static final String TITLE = "The status code that lies";
    private static final String CLAIM = "I can write an API test that tells the right answer from a wrong status code.";
    private static final CatalogItem PREDICTION = item("rest-assured/01-first-request/prediction-1", "prediction");
    private static final CatalogItem FIRST = item("rest-assured/01-first-request/exercise-1", "exercise");
    private static final CatalogItem SECOND = item("rest-assured/01-first-request/exercise-2", "exercise");
    private static final Lesson LESSON = new Lesson("rest-assured/01-first-request", "rest-assured", 1, TITLE, CLAIM,
            List.of(PREDICTION, FIRST, SECOND));
    private static final ExercisePlace FIRST_PLACE = new ExercisePlace(FIRST.id(),
            "src/test/java/academy/restassured/lesson01/FirstRequestExerciseTest.java", "FirstRequestExerciseTest.java",
            32, OptionalInt.of(25));
    private static final ExercisePlace SECOND_PLACE = new ExercisePlace(SECOND.id(),
            "src/test/java/academy/restassured/lesson01/SecondExerciseTest.java", "SecondExerciseTest.java", 14,
            OptionalInt.empty());

    /** The title and the claim are the front-matter's, word for word. */
    @TestCase("TEST-CONDITION-CONTRACT-10")
    @Test
    void theTitleAndTheClaimAreTheFrontMattersWordForWord() {
        LessonPageModel page = LessonPageModelBuilder.build(LESSON, List.of(), Map.of());

        assertThat(page.title()).as("the title, word for word").isEqualTo(TITLE);
        assertThat(page.claim()).as("the claim, word for word").isEqualTo(CLAIM);
    }

    /** The prediction pointer names the file and the line of the prediction comment. */
    @TestCase("TEST-CONDITION-CONTRACT-10")
    @Test
    void thePredictionPointerNamesTheFileAndLineOfThePredictionComment() {
        LessonPageModel page = LessonPageModelBuilder.build(LESSON, List.of(), Map.of(FIRST.id(), FIRST_PLACE));

        assertThat(page.prediction()).as("the learner's test file and the line above the TODO")
                .contains("FirstRequestExerciseTest.java:25");
        assertThat(page.predictionShown()).as("the pointer, once, for the page to show")
                .containsExactly("FirstRequestExerciseTest.java:25");
    }

    /** The pointer comes from the first exercise whose file holds a prediction comment. */
    @TestCase("TEST-CONDITION-CONTRACT-10")
    @Test
    void thePointerComesFromTheFirstExerciseWithAPredictionComment() {
        LessonPageModel page = LessonPageModelBuilder.build(LESSON, List.of(),
                Map.of(FIRST.id(), new ExercisePlace(FIRST.id(), FIRST_PLACE.path(), FIRST_PLACE.fileName(), 32,
                                OptionalInt.empty()),
                        SECOND.id(), new ExercisePlace(SECOND.id(), SECOND_PLACE.path(), SECOND_PLACE.fileName(), 14,
                                OptionalInt.of(9))));

        assertThat(page.prediction()).as("exercise 1's file holds no prediction comment, exercise 2's does")
                .contains("SecondExerciseTest.java:9");
    }

    /** A lesson with no prediction item has no pointer, even when a file holds a prediction comment. */
    @TestCase("TEST-CONDITION-CONTRACT-10")
    @Test
    void aLessonWithNoPredictionItemHasNoPointer() {
        Lesson noPrediction = new Lesson(LESSON.id(), LESSON.course(), 1, TITLE, CLAIM, List.of(FIRST));

        LessonPageModel page = LessonPageModelBuilder.build(noPrediction, List.of(), Map.of(FIRST.id(), FIRST_PLACE));

        assertThat(page.prediction()).as("the front-matter names no prediction").isEmpty();
        assertThat(page.predictionShown()).as("nothing for the page to show").isEmpty();
    }

    /** A lesson whose exercise files hold no prediction comment has no pointer. */
    @TestCase("TEST-CONDITION-CONTRACT-10")
    @Test
    void aLessonWhoseFilesHoldNoPredictionCommentHasNoPointer() {
        LessonPageModel page = LessonPageModelBuilder.build(LESSON, List.of(), Map.of(SECOND.id(), SECOND_PLACE));

        assertThat(page.prediction()).as("no file to point to").isEmpty();
    }

    /** Each exercise keeps the number and state the Lessons page gives it. */
    @TestCase("TEST-CONDITION-CONTRACT-08")
    @Test
    void eachExerciseKeepsItsNumberAndState() {
        ItemSummary started = new ItemSummary(FIRST.id(), 1, "FAILED", List.of(), "event-1",
                "2026-12-19T08:00:00.000Z", false, new Catch(1, 3));

        LessonPageModel page = LessonPageModelBuilder.build(LESSON, List.of(started), Map.of());

        assertThat(page.exercises()).extracting(exercise -> exercise.exercise().number())
                .as("the exercises, numbered from 1, the prediction item left out").containsExactly(1, 2);
        assertThat(page.exercises()).extracting(exercise -> exercise.exercise().state())
                .as("each exercise's state from its attempts").containsExactly(State.IN_PROGRESS, State.NOT_STARTED);
    }

    /** An exercise with a place has its copy line, file name:line. */
    @Test
    void anExerciseWithAPlaceHasItsCopyLine() {
        LessonPageModel page = LessonPageModelBuilder.build(LESSON, List.of(), Map.of(FIRST.id(), FIRST_PLACE));

        ExerciseOnPage first = page.exercises().getFirst();
        assertThat(first.placeShown()).extracting(ExercisePlace::copyLine)
                .as("the copy line the page shows beside exercise 1").containsExactly("FirstRequestExerciseTest.java:32");
    }

    /** An exercise with no place has no copy line. */
    @Test
    void anExerciseWithNoPlaceHasNoCopyLine() {
        LessonPageModel page = LessonPageModelBuilder.build(LESSON, List.of(), Map.of(FIRST.id(), FIRST_PLACE));

        ExerciseOnPage second = page.exercises().getLast();
        assertThat(second.place()).as("control: the locator found no place for exercise 2").isEmpty();
        assertThat(second.placeShown()).as("no copy line for the page to show").isEmpty();
    }

    /** A place's prediction pointer is file name:line. */
    @Test
    void aPlacesPredictionPointerIsFileNameAndLine() {
        assertThat(FIRST_PLACE.predictionPointer()).as("a file with a prediction comment")
                .contains("FirstRequestExerciseTest.java:25");
    }

    /** A place whose file holds no prediction comment has no prediction pointer. */
    @Test
    void aPlaceWithNoPredictionCommentHasNoPointer() {
        assertThat(SECOND_PLACE.predictionPointer()).as("a file with no prediction comment").isEmpty();
    }

    private static CatalogItem item(String id, String type) {
        return new CatalogItem(id, type, List.of(), 3, 1, false);
    }
}
