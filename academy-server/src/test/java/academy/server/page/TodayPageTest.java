package academy.server.page;

import academy.server.Learner;
import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.page.NextItemModel.Exercise;
import academy.server.progress.Catch;
import academy.server.progress.ItemSummary;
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
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Today's next item (screen contract spec TEST-CONDITION-CONTRACT-06): the first exercise, in lesson and item order,
 * that no attempt has completed; and the part of the page that shows it and loads it again on a change.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TodayPageTest {

    private static final CatalogItem THEORY = item("rest-assured/01-first-request/theory-1", "theory");
    private static final CatalogItem FIRST = item("rest-assured/01-first-request/exercise-1", "exercise");
    private static final CatalogItem SECOND = item("rest-assured/01-first-request/exercise-2", "exercise");
    private static final CatalogItem THIRD = item("rest-assured/02-response-bodies/exercise-1", "exercise");
    private static final Lesson LESSON_ONE = lesson(1, "The status code that lies", THEORY, FIRST, SECOND);
    private static final Lesson LESSON_TWO = lesson(2, "Right shape, wrong data", THIRD);
    private static final List<Lesson> COURSE = List.of(LESSON_ONE, LESSON_TWO);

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
    ITemplateEngine templates;

    /** With no exercise started, the first exercise of the first lesson is next, after the items that are not one. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void withNoExerciseStartedTheFirstExerciseIsNext() {
        NextItemModel next = NextItemModelBuilder.build(COURSE, List.of());

        assertThat(next.next()).as("the first exercise in lesson and item order, with its lesson's title")
                .contains(new Exercise("The status code that lies", "/lessons/rest-assured/01-first-request", FIRST.id(),
                        1));
    }

    /** Once the first exercise is complete, the exercise after it is next. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void aCompleteExerciseMovesTheNextItemOn() {
        NextItemModel next = NextItemModelBuilder.build(COURSE, List.of(summary(FIRST, true)));

        assertThat(next.next()).as("the exercise after the complete one")
                .contains(new Exercise("The status code that lies", "/lessons/rest-assured/01-first-request",
                        SECOND.id(), 2));
    }

    /** An exercise that was run but whose visible bugs were not all caught stays next. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void anAttemptedExerciseThatIsNotCompleteStaysNext() {
        NextItemModel next = NextItemModelBuilder.build(COURSE, List.of(summary(FIRST, false)));

        assertThat(next.next()).as("a run that let a bug escape does not move the next item on")
                .contains(new Exercise("The status code that lies", "/lessons/rest-assured/01-first-request", FIRST.id(),
                        1));
    }

    /** With one exercise left, that one is next, wherever it is. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void withOneExerciseLeftThatOneIsNext() {
        NextItemModel next = NextItemModelBuilder.build(COURSE, List.of(summary(FIRST, true), summary(THIRD, true)));

        assertThat(next.next()).as("the one exercise not complete, though a later lesson's is")
                .contains(new Exercise("The status code that lies", "/lessons/rest-assured/01-first-request",
                        SECOND.id(), 2));
    }

    /** With every exercise complete there is no next item. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void withEveryExerciseCompleteThereIsNoNextItem() {
        NextItemModel next = NextItemModelBuilder.build(COURSE,
                List.of(summary(FIRST, true), summary(SECOND, true), summary(THIRD, true)));

        assertThat(next.next()).as("nothing is left to do").isEmpty();
        assertThat(next.allComplete()).as("the page says every exercise is complete").isTrue();
    }

    /** A catalog with no lesson has no next item. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void anEmptyCatalogHasNoNextItem() {
        NextItemModel next = NextItemModelBuilder.build(List.of(), List.of());

        assertThat(next.next()).as("a clone with no lesson read").isEmpty();
    }

    /** An item that is not an exercise never becomes the next item: no test run ever completes it. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void anItemThatIsNotAnExerciseIsNeverNext() {
        Lesson readingOnly = lesson(1, "The status code that lies", THEORY,
                item("rest-assured/01-first-request/example-1", "example"));

        NextItemModel next = NextItemModelBuilder.build(List.of(readingOnly), List.of());

        assertThat(next.next()).as("a lesson of theory and examples only has no next item").isEmpty();
    }

    /** For a new home, the page's next item names lesson 01's exercise and its lesson's title. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void aNewHomeShowsTheFirstExerciseOfTheCourse() {
        String fragment = Learner.get(port, "/today/next-item");

        assertThat(fragment).as("the lesson title, from the lesson's front-matter")
                .contains("The status code that lies");
        assertThat(fragment).as("the exercise's words, from the product").contains("Exercise 1");
        assertThat(fragment).as("the label before it").contains("Next");
    }

    /** The next item's lesson title links to the lesson's page. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void theNextItemsLessonTitleLinksToTheLessonsPage() {
        String fragment = Learner.get(port, "/today/next-item");

        assertThat(fragment).as("the lesson title, as a link to lesson 01's page")
                .contains("<a href=\"/lessons/rest-assured/01-first-request\">The status code that lies</a>");
    }

    /** The next item holds the exercise's ID as data on its element and never shows it as text. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void theNextItemHoldsTheExercisesIdAsDataAndNeverShowsIt() {
        String fragment = Learner.get(port, "/today/next-item");

        assertThat(fragment).as("the ID as data, for a test that follows the next item")
                .contains("data-item=\"rest-assured/01-first-request/exercise-1\"");
        assertThat(fragment).as("never as shown text").doesNotContain(">rest-assured/01-first-request/exercise-1<");
    }

    /** With no next item, the page says every exercise is complete. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void withNoNextItemThePageSaysEveryExerciseIsComplete() {
        String fragment = templates.process("fragments/next-item", Set.of("next-item"),
                new Context(Locale.ENGLISH, Map.of("nextItem", new NextItemModel(Optional.empty()))));

        assertThat(fragment).as("the none text, word for word").contains("Every exercise is complete.");
    }

    /** While an exercise is left, the page names it and does not say every exercise is complete. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void whileAnExerciseIsLeftThePageDoesNotSayEveryExerciseIsComplete() {
        NextItemModel next = new NextItemModel(Optional.of(new Exercise("The status code that lies",
                "/lessons/rest-assured/01-first-request", FIRST.id(), 1)));

        String fragment = templates.process("fragments/next-item", Set.of("next-item"),
                new Context(Locale.ENGLISH, Map.of("nextItem", next)));

        assertThat(fragment).as("control: the exercise left is named").contains("Exercise 1");
        assertThat(fragment).as("the none text shows only when no exercise is left")
                .doesNotContain("Every exercise is complete.");
    }

    /** The start address shows Today, the page a learner starts on. */
    @Test
    void theStartAddressShowsToday() {
        String page = Learner.get(port, "/");

        assertThat(page).as("Today's own page, marked in the menu")
                .contains("<a href=\"/today\" aria-current=\"page\">Today</a>");
        assertThat(page).as("with the place its next item loads into").contains("hx-get=\"/today/next-item\"");
    }

    /** Today asks the server for its next item at the next item's own address. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void todayAsksTheServerForItsNextItem() {
        String page = Learner.get(port, "/today");

        assertThat(page).as("the address of the next item's part").contains("hx-get=\"/today/next-item\"");
    }

    /** Today asks for its next item again whenever the page hears that progress changed. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void todayAsksForItsNextItemAgainWhenProgressChanges() {
        String page = Learner.get(port, "/today");

        assertThat(page).as("loaded with the page, and again on the event the page script fires")
                .contains("hx-trigger=\"load, kalinka-changed from:body\"");
    }

    private static CatalogItem item(String id, String type) {
        return new CatalogItem(id, type, List.of(), 3, 1, false);
    }

    private static Lesson lesson(int order, String title, CatalogItem... items) {
        String id = items[0].id().substring(0, items[0].id().lastIndexOf('/'));
        return new Lesson(id, "rest-assured", order, title, "I can test it.", List.of(items));
    }

    private static ItemSummary summary(CatalogItem exercise, boolean complete) {
        return new ItemSummary(exercise.id(), 1, "FAILED", List.of(), "event-1", "2026-12-19T08:00:00.000Z", complete,
                new Catch(complete ? 3 : 1, 3));
    }
}
