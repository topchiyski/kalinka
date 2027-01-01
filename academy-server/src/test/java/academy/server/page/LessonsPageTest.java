package academy.server.page;

import academy.server.Learner;
import academy.server.ingest.Ingestor;
import academy.server.page.LessonsModel.CourseEntry;
import academy.server.page.LessonsModel.ExerciseEntry;
import academy.server.page.LessonsModel.LessonEntry;
import academy.server.page.LessonsModel.State;
import academy.server.progress.CourseProgress;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Lessons page (frontend spec TEST-CONDITION-FRONTEND-04): the list of lessons with each exercise's state and the
 * course's counts, rendered by the server, and the part of the page that loads the list again on a change.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LessonsPageTest {

    @TempDir
    static Path home;

    /** The test's own academy home, never the learner's. */
    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    Ingestor ingestor;

    @Autowired
    ITemplateEngine templates;

    /** The list names lesson 01 by its title, as a link to its own page. */
    @TestCase("TEST-CONDITION-FRONTEND-04")
    @Test
    void theListLinksEachLessonByItsTitle() {
        String list = Learner.get(port, "/lessons/list");

        assertThat(list).as("lesson 01's title, from its front-matter, linking to its page")
                .contains("<a href=\"/lessons/rest-assured/01-first-request\">The status code that lies</a>");
    }

    /** The list names each exercise by its words, never by its ID. */
    @TestCase("TEST-CONDITION-FRONTEND-04")
    @Test
    void theListNamesEachExerciseByItsWords() {
        String list = Learner.get(port, "/lessons/list");

        assertThat(list).as("an exercise named by its words, never by its ID").contains(">Exercise 1<")
                .doesNotContain(">rest-assured/01-first-request/exercise-1<");
    }

    /** A new home shows every exercise as not started. */
    @TestCase("TEST-CONDITION-FRONTEND-04")
    @Test
    void aNewHomeShowsEveryExerciseAsNotStarted() {
        String list = Learner.get(port, "/lessons/list");

        assertThat(list).as("no run yet, so every exercise is not started").contains(">Not started<")
                .doesNotContain(">In progress<").doesNotContain(">Complete<");
    }

    /** The counts line holds the two counts of the progress answer, and no percentage. */
    @TestCase("TEST-CONDITION-FRONTEND-04")
    @Test
    void theCountsLineHoldsTheTwoCountsOfTheProgressAnswer() {
        CourseProgress course = ingestor.progress().courses().getFirst();

        String list = Learner.get(port, "/lessons/list");

        assertThat(list).as("the course's counts, exactly as the progress answer holds them")
                .contains(">" + course.itemsComplete() + " of " + course.itemsTotal() + " exercises complete<");
        assertThat(list).as("two counts, never a percentage").doesNotContain("%");
    }

    /** Each state shows its own words. */
    @TestCase("TEST-CONDITION-FRONTEND-04")
    @Test
    void eachStateShowsItsOwnWords() {
        LessonEntry lesson = new LessonEntry("The status code that lies", "/lessons/rest-assured/01-first-request",
                List.of(exercise(1, false, State.NOT_STARTED), exercise(2, false, State.IN_PROGRESS),
                        exercise(3, false, State.COMPLETE)));

        String list = render(lesson);

        assertThat(list).as("the not started words").contains(">Not started<");
        assertThat(list).as("the in progress words").contains(">In progress<");
        assertThat(list).as("the complete words").contains(">Complete<");
    }

    /** An exercise of the final project is marked with its words, and no other exercise is. */
    @TestCase("TEST-CONDITION-FRONTEND-04")
    @Test
    void aFinalProjectExerciseIsMarked() {
        LessonEntry project = new LessonEntry("The contract that drifted, and the final project",
                "/lessons/rest-assured/08-maintainable-suites-and-final-project",
                List.of(exercise(1, false, State.NOT_STARTED), exercise(2, true, State.NOT_STARTED)));

        String list = render(project);

        assertThat(list).as("the final project words, once, for the one exercise of the final project")
                .containsOnlyOnce(">Final project<");
    }

    /** The Lessons page marks Lessons in the menu as the page shown. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void theLessonsPageMarksLessonsInTheMenu() {
        String page = Learner.get(port, "/lessons");

        assertThat(page).as("Lessons is in the menu, with its words, marked as the page shown")
                .contains("<a href=\"/lessons\" aria-current=\"page\">Lessons</a>");
    }

    /** The Lessons page asks the server for its list at the list's own address. */
    @TestCase("TEST-CONDITION-FRONTEND-04")
    @Test
    void theLessonsPageAsksTheServerForItsList() {
        String page = Learner.get(port, "/lessons");

        assertThat(page).as("the address of the list's part").contains("hx-get=\"/lessons/list\"");
    }

    /** The Lessons page asks for its list again whenever the page hears that progress changed. */
    @TestCase("TEST-CONDITION-FRONTEND-04")
    @Test
    void theLessonsPageAsksForItsListAgainWhenProgressChanges() {
        String page = Learner.get(port, "/lessons");

        assertThat(page).as("loaded with the page, and again on the event the page script fires")
                .contains("hx-trigger=\"load, kalinka-changed from:body\"");
    }

    private String render(LessonEntry lesson) {
        LessonsModel model = new LessonsModel(List.of(new CourseEntry("rest-assured", 0, 11, List.of(lesson))));
        return templates.process("fragments/lessons-list", Set.of("lessons-list"),
                new Context(Locale.ENGLISH, Map.of("lessons", model)));
    }

    private static ExerciseEntry exercise(int number, boolean finalProject, State state) {
        return new ExerciseEntry("rest-assured/01-first-request/exercise-" + number, number, finalProject, state);
    }
}
