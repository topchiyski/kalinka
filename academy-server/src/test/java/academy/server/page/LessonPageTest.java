package academy.server.page;

import academy.server.Learner;
import academy.server.RawHttp;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A lesson page (frontend spec TEST-CONDITION-FRONTEND-16), rendered by the server from the real course: the title and
 * the claim from the front-matter, the pointer to the prediction, and where to write each exercise's test. Its only
 * buttons open an exercise's file in the IDE; it holds no form or input, and it answers GET only. The offer of the
 * course videos, which stands there while one is missing, has its own test (CourseVideosTest).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LessonPageTest {

    private static final String LESSON_ONE = "/lessons/rest-assured/01-first-request";

    @TempDir
    static Path home;

    /** The test's own academy home, never the learner's. */
    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    /** Lesson 01's page shows its title and its claim, word for word from the front-matter. */
    @TestCase("TEST-CONDITION-FRONTEND-16")
    @Test
    void lessonOnesPageShowsItsTitleAndClaim() {
        String page = Learner.get(port, LESSON_ONE);

        assertThat(page).as("the title, from the front-matter").contains(">The status code that lies<");
        assertThat(page).as("the claim, word for word from the front-matter")
                .contains(">I can write an API test that tells the right answer from a wrong status code.<");
    }

    /** Lesson 01's page points to the prediction comment in the learner's test file. */
    @TestCase("TEST-CONDITION-FRONTEND-16")
    @Test
    void lessonOnesPagePointsToThePredictionComment() {
        String page = Learner.get(port, LESSON_ONE);

        assertThat(page).as("the lead words of the pointer")
                .contains(">Before you write the test, write your prediction above the TODO in<");
        assertThat(page).as("the file and line of the prediction comment, read from the course")
                .contains("<code>FirstRequestExerciseTest.java:25</code>");
    }

    /** Lesson 01's page says where to write exercise 1's test, as file name:line. */
    @TestCase("TEST-CONDITION-FRONTEND-16")
    @Test
    void lessonOnesPageSaysWhereToWriteTheTest() {
        String page = Learner.get(port, LESSON_ONE);

        assertThat(page).as("the exercise, by its words").contains(">Exercise 1<");
        assertThat(page).as("the lead words of the copy line").contains(">Write your test in<");
        assertThat(page).as("the TODO line of exercise 1's test file, read from the course")
                .contains("<code>FirstRequestExerciseTest.java:32</code>");
    }

    /** Each exercise of course 1 shows where to write its test, as file name:line read from the course's own files. */
    @TestCase("TEST-CONDITION-FRONTEND-16")
    @ParameterizedTest(name = "{0} shows {1}")
    @CsvSource({
        "01-first-request, FirstRequestExerciseTest.java:32",
        "02-response-bodies, ResponseBodyExerciseTest.java:33",
        "03-collections-and-pagination, CollectionsExerciseTest.java:32",
        "04-creating-resources, CreateExerciseTest.java:32",
        "05-negative-and-boundary-tests, BoundaryExerciseTest.java:47",
        "06-updates-deletes-and-isolation, UpdateExerciseTest.java:33",
        "07-authentication-and-authorization, AuthExerciseTest.java:38",
        "08-maintainable-suites-and-final-project, MaintainableExerciseTest.java:32",
        "08-maintainable-suites-and-final-project, OrdersFinalProjectTest.java:26",
        "08-maintainable-suites-and-final-project, OrdersFinalProjectTest.java:39",
        "08-maintainable-suites-and-final-project, OrdersFinalProjectTest.java:52"
    })
    void eachExerciseOfTheCourseShowsWhereToWriteItsTest(String lesson, String copyLine) {
        String page = Learner.get(port, "/lessons/rest-assured/" + lesson);

        assertThat(page).as("the copy line of the exercise's place in lesson %s", lesson)
                .contains("<code>" + copyLine + "</code>");
    }

    /** Each lesson of course 1 points to the prediction comment of its first exercise's test file. */
    @TestCase("TEST-CONDITION-FRONTEND-16")
    @ParameterizedTest(name = "{0} points to {1}")
    @CsvSource({
        "01-first-request, FirstRequestExerciseTest.java:25",
        "02-response-bodies, ResponseBodyExerciseTest.java:26",
        "03-collections-and-pagination, CollectionsExerciseTest.java:25",
        "04-creating-resources, CreateExerciseTest.java:25",
        "05-negative-and-boundary-tests, BoundaryExerciseTest.java:41",
        "06-updates-deletes-and-isolation, UpdateExerciseTest.java:26",
        "07-authentication-and-authorization, AuthExerciseTest.java:31",
        "08-maintainable-suites-and-final-project, MaintainableExerciseTest.java:25"
    })
    void eachLessonOfTheCoursePointsToItsPrediction(String lesson, String pointer) {
        String page = Learner.get(port, "/lessons/rest-assured/" + lesson);

        assertThat(page).as("the prediction pointer of lesson %s, once", lesson)
                .containsOnlyOnce("<code>" + pointer + "</code>");
    }

    /** The lesson page's only buttons open an exercise's file, one per exercise with a place; no form, no input. */
    @TestCase("TEST-CONDITION-FRONTEND-16")
    @Test
    void theLessonPagesOnlyButtonsOpenAnExercisesFile() {
        String page = Learner.get(port, LESSON_ONE).replaceFirst("(?s)<section id=\"videos\".*?</section>", "");

        // A button with no hx-post stays as its whole tag, so it fails the comparison too.
        List<String> openAddresses = Pattern.compile("<button[^>]*").matcher(page).results().map(MatchResult::group)
                .map(button -> button.replaceFirst("(?s).*hx-post=\"([^\"]*)\".*", "$1")).toList();
        assertThat(openAddresses).as("the only request the page sends is the open request: one button for lesson 01's"
                + " one exercise with a place").containsExactly(LESSON_ONE + "/exercises/1/open");
        assertThat(page).as("the only request the page sends is the open request")
                .doesNotContain("<form").doesNotContain("<input");
    }

    /** The lesson page marks Lessons in the menu. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void theLessonPageMarksLessonsInTheMenu() {
        String page = Learner.get(port, LESSON_ONE);

        assertThat(page).as("a lesson page belongs to Lessons")
                .contains("<a href=\"/lessons\" aria-current=\"page\">Lessons</a>");
    }

    /** A lesson the catalog does not hold answers 404. */
    @Test
    void aLessonTheCatalogDoesNotHoldAnswers404() throws IOException {
        RawHttp.Response response = new RawHttp(port).send("GET", "/lessons/rest-assured/99-no-such-lesson");

        assertThat(response.status()).as("no lesson 99 in the course").isEqualTo(404);
    }

    /** A course the catalog does not hold answers 404, even with a lesson name another course has. */
    @Test
    void aCourseTheCatalogDoesNotHoldAnswers404() throws IOException {
        RawHttp.Response response = new RawHttp(port).send("GET", "/lessons/no-such-course/01-first-request");

        assertThat(response.status()).as("lesson 01 belongs to rest-assured only").isEqualTo(404);
    }

    /** The lesson page answers GET only. */
    @Test
    void theLessonPageAnswersGetOnly() throws IOException {
        RawHttp.Response response = new RawHttp(port).send("POST", LESSON_ONE,
                "Origin: http://localhost:" + port, "X-Academy-Client: academy-page");

        assertThat(response.status()).as("a POST from the page itself, refused as a method the page has not")
                .isEqualTo(405);
    }
}
