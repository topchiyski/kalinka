package academy.server.page;

import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.page.LessonsModel.CourseEntry;
import academy.server.page.LessonsModel.ExerciseEntry;
import academy.server.page.LessonsModel.LessonEntry;
import academy.server.page.LessonsModel.State;
import academy.server.progress.Catch;
import academy.server.progress.CourseProgress;
import academy.server.progress.ItemSummary;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Lessons page's model (screen contract spec TEST-CONDITION-CONTRACT-08 and TEST-CONDITION-CONTRACT-09): the state
 * of each exercise, worked out in Java from its attempts, and the course's counts exactly as the progress answer holds
 * them.
 */
class LessonsModelTest {

    private static final String COURSE = "rest-assured";
    private static final Catch NO_CATCH = new Catch(0, 0);
    private static final CatalogItem THEORY = item("rest-assured/01-first-request/theory-1", "theory", false);
    private static final CatalogItem FIRST = item("rest-assured/01-first-request/exercise-1", "exercise", false);
    private static final CatalogItem SECOND = item("rest-assured/01-first-request/exercise-2", "exercise", false);
    private static final CatalogItem PROJECT =
            item("rest-assured/02-response-bodies/exercise-1", "exercise", true);
    private static final Lesson LESSON_ONE = lesson(COURSE, "rest-assured/01-first-request", 1,
            "The status code that lies", THEORY, FIRST, SECOND);
    private static final Lesson LESSON_TWO = lesson(COURSE, "rest-assured/02-response-bodies", 2,
            "Right shape, wrong data", PROJECT);
    private static final List<Lesson> CATALOG = List.of(LESSON_ONE, LESSON_TWO);

    /** An exercise with no attempt is not started. */
    @TestCase("TEST-CONDITION-CONTRACT-08")
    @Test
    void anExerciseWithNoAttemptIsNotStarted() {
        LessonsModel model = LessonsModelBuilder.build(CATALOG, List.of(), List.of(progress(0, 3)));

        assertThat(firstExercise(model).state()).as("no run of the exercise yet").isEqualTo(State.NOT_STARTED);
    }

    /** An exercise whose summary counts no attempt is not started either. */
    @TestCase("TEST-CONDITION-CONTRACT-08")
    @Test
    void anExerciseWhoseSummaryCountsNoAttemptIsNotStarted() {
        LessonsModel model =
                LessonsModelBuilder.build(CATALOG, List.of(summary(FIRST, 0, false)), List.of(progress(0, 3)));

        assertThat(firstExercise(model).state()).as("a summary with zero attempts, the boundary of in progress")
                .isEqualTo(State.NOT_STARTED);
    }

    /** An exercise with attempts that is not complete is in progress. */
    @TestCase("TEST-CONDITION-CONTRACT-08")
    @Test
    void anExerciseWithAttemptsThatIsNotCompleteIsInProgress() {
        LessonsModel model =
                LessonsModelBuilder.build(CATALOG, List.of(summary(FIRST, 2, false)), List.of(progress(0, 3)));

        assertThat(firstExercise(model).state()).as("runs that let a visible bug escape")
                .isEqualTo(State.IN_PROGRESS);
    }

    /** An exercise that an attempt completed is complete. */
    @TestCase("TEST-CONDITION-CONTRACT-08")
    @Test
    void anExerciseThatAnAttemptCompletedIsComplete() {
        LessonsModel model =
                LessonsModelBuilder.build(CATALOG, List.of(summary(FIRST, 1, true)), List.of(progress(1, 3)));

        assertThat(firstExercise(model).state()).as("a run that caught every visible bug").isEqualTo(State.COMPLETE);
    }

    /** Each state names its words by the key the page reads from messages.properties. */
    @TestCase("TEST-CONDITION-CONTRACT-08")
    @Test
    void eachStateNamesTheKeyOfItsWords() {
        assertThat(State.values()).extracting(State::words)
                .as("the message keys of not started, in progress and complete")
                .containsExactly("state.not-started", "state.in-progress", "state.complete");
    }

    /** Only exercises are listed: no other item has a state a test run can change. */
    @TestCase("TEST-CONDITION-CONTRACT-08")
    @Test
    void onlyExercisesAreListed() {
        LessonsModel model = LessonsModelBuilder.build(CATALOG, List.of(), List.of(progress(0, 3)));

        assertThat(lessons(model).getFirst().exercises()).extracting(ExerciseEntry::item)
                .as("lesson 01's exercises, its theory left out")
                .containsExactly(FIRST.id(), SECOND.id());
    }

    /** Exercises are numbered by their place among the lesson's exercises, from 1. */
    @TestCase("TEST-CONDITION-CONTRACT-08")
    @Test
    void exercisesAreNumberedByTheirPlaceInTheLesson() {
        LessonsModel model = LessonsModelBuilder.build(CATALOG, List.of(), List.of(progress(0, 3)));

        assertThat(lessons(model).getFirst().exercises()).extracting(ExerciseEntry::number)
                .as("the numbers the page shows as Exercise 1 and Exercise 2").containsExactly(1, 2);
    }

    /** An exercise of the final project is flagged, and no other is. */
    @TestCase("TEST-CONDITION-CONTRACT-08")
    @Test
    void aFinalProjectExerciseIsFlagged() {
        LessonsModel model = LessonsModelBuilder.build(CATALOG, List.of(), List.of(progress(0, 3)));

        assertThat(lessons(model)).flatExtracting(LessonEntry::exercises).extracting(ExerciseEntry::finalProject)
                .as("the final project flag of each exercise, from the front-matter")
                .containsExactly(false, false, true);
    }

    /** With no exercise complete, the counts are zero of the total, as the progress answer holds them. */
    @TestCase("TEST-CONDITION-CONTRACT-09")
    @Test
    void withNoExerciseCompleteTheCountsAreZeroOfTheTotal() {
        LessonsModel model = LessonsModelBuilder.build(CATALOG, List.of(), List.of(progress(0, 3)));

        CourseEntry course = model.courses().getFirst();
        assertThat(course.itemsComplete()).as("exercises complete, from the progress answer").isZero();
        assertThat(course.itemsTotal()).as("exercises in the course, from the progress answer").isEqualTo(3);
    }

    /** With every exercise complete, the counts are the total of the total, as the progress answer holds them. */
    @TestCase("TEST-CONDITION-CONTRACT-09")
    @Test
    void withEveryExerciseCompleteTheCountsAreTheTotalOfTheTotal() {
        List<ItemSummary> items = List.of(summary(FIRST, 1, true), summary(SECOND, 1, true), summary(PROJECT, 1, true));

        LessonsModel model = LessonsModelBuilder.build(CATALOG, items, List.of(progress(3, 3)));

        CourseEntry course = model.courses().getFirst();
        assertThat(course.itemsComplete()).as("exercises complete, from the progress answer").isEqualTo(3);
        assertThat(course.itemsTotal()).as("exercises in the course, from the progress answer").isEqualTo(3);
    }

    /** The counts are the progress answer's own, never counted again from the items. */
    @TestCase("TEST-CONDITION-CONTRACT-09")
    @Test
    void theCountsAreTheProgressAnswersOwn() {
        LessonsModel model = LessonsModelBuilder.build(CATALOG, List.of(), List.of(progress(2, 7)));

        CourseEntry course = model.courses().getFirst();
        assertThat(course.itemsComplete()).as("the answer's complete count, though no item summary says so")
                .isEqualTo(2);
        assertThat(course.itemsTotal()).as("the answer's total, though the lessons here hold three exercises")
                .isEqualTo(7);
    }

    /** Each course lists its own lessons, in order, under its own counts. */
    @TestCase("TEST-CONDITION-CONTRACT-09")
    @Test
    void eachCourseListsItsOwnLessonsInOrder() {
        Lesson otherCourse = lesson("other", "other/01-start", 1, "Another start",
                item("other/01-start/exercise-1", "exercise", false));
        List<Lesson> catalog = List.of(LESSON_ONE, LESSON_TWO, otherCourse);
        List<CourseProgress> courses =
                List.of(progress(0, 3), new CourseProgress("other", 0, 1, NO_CATCH, NO_CATCH));

        LessonsModel model = LessonsModelBuilder.build(catalog, List.of(), courses);

        assertThat(model.courses()).extracting(CourseEntry::course).as("the courses, in catalog order")
                .containsExactly(COURSE, "other");
        assertThat(model.courses().getFirst().lessons()).extracting(LessonEntry::title)
                .as("the first course's lessons, in order, and no lesson of another course")
                .containsExactly("The status code that lies", "Right shape, wrong data");
        assertThat(model.courses().getLast().lessons()).extracting(LessonEntry::title)
                .as("the second course's one lesson").containsExactly("Another start");
    }

    /** A lesson's address is its course and the last part of its ID, under /lessons. */
    @Test
    void aLessonsAddressIsItsCourseAndTheLastPartOfItsId() {
        LessonsModel model = LessonsModelBuilder.build(CATALOG, List.of(), List.of(progress(0, 3)));

        assertThat(lessons(model)).extracting(LessonEntry::address).as("the addresses of the lesson pages")
                .containsExactly("/lessons/rest-assured/01-first-request", "/lessons/rest-assured/02-response-bodies");
    }

    private static List<LessonEntry> lessons(LessonsModel model) {
        return model.courses().getFirst().lessons();
    }

    private static ExerciseEntry firstExercise(LessonsModel model) {
        return lessons(model).getFirst().exercises().getFirst();
    }

    private static CatalogItem item(String id, String type, boolean finalProject) {
        return new CatalogItem(id, type, List.of(), 3, 1, finalProject);
    }

    private static Lesson lesson(String course, String id, int order, String title, CatalogItem... items) {
        return new Lesson(id, course, order, title, "I can test it.", List.of(items));
    }

    private static ItemSummary summary(CatalogItem exercise, long attempts, boolean complete) {
        return new ItemSummary(exercise.id(), attempts, "FAILED", List.of(), "event-1", "2026-12-19T08:00:00.000Z",
                complete, new Catch(complete ? 3 : 1, 3));
    }

    private static CourseProgress progress(int complete, int total) {
        return new CourseProgress(COURSE, complete, total, NO_CATCH, NO_CATCH);
    }
}
