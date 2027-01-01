package academy.server.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** The lesson catalog read from the real course files, and from broken or missing ones. */
class LessonCatalogTest {

    private static final String LESSON_06_EXERCISE_1 = "rest-assured/06-updates-deletes-and-isolation/exercise-1";
    private static final String LESSON_08_EXERCISE_1 =
            "rest-assured/08-maintainable-suites-and-final-project/exercise-1";
    private static final String LESSON_08_EXERCISE_2 =
            "rest-assured/08-maintainable-suites-and-final-project/exercise-2";

    private final List<String> warnings = new ArrayList<>();

    @Test
    void theRealCourseHasEightLessonsInOrder() {
        LessonCatalog catalog = realCatalog();

        assertThat(catalog.lessons()).extracting(Lesson::id).as("lessons of course 1 in order").containsExactly(
                "rest-assured/01-first-request", "rest-assured/02-response-bodies",
                "rest-assured/03-collections-and-pagination", "rest-assured/04-creating-resources",
                "rest-assured/05-negative-and-boundary-tests", "rest-assured/06-updates-deletes-and-isolation",
                "rest-assured/07-authentication-and-authorization",
                "rest-assured/08-maintainable-suites-and-final-project");
        assertThat(warnings).as("warnings while reading the real course").isEmpty();
    }

    @Test
    void eachClaimIsReadWordForWord() {
        Lesson lessonOne = realCatalog().lessons().getFirst();

        assertThat(lessonOne.claim()).as("lesson 01's claim").isEqualTo("I can write an API test that tells the right "
                + "answer from a wrong status code.");
    }

    @Test
    void aLessonsTitleCourseAndOrderAreReadFromItsFrontMatter() {
        Lesson lessonOne = realCatalog().lessons().getFirst();

        assertThat(lessonOne).as("lesson 01's title, course and order")
                .extracting(Lesson::title, Lesson::course, Lesson::order)
                .containsExactly("The status code that lies", "rest-assured", 1);
    }

    @Test
    void anItemsTotalIsItsVisibleBugsPlusItsHiddenBugs() {
        Map<String, CatalogItem> items = itemsById(realCatalog());

        assertThat(items.get(LESSON_06_EXERCISE_1).total()).as("%s: 4 visible bugs and 1 hidden", LESSON_06_EXERCISE_1)
                .isEqualTo(5);
        assertThat(items.get(LESSON_08_EXERCISE_2).total()).as("%s: 0 visible bugs and 4 hidden", LESSON_08_EXERCISE_2)
                .isEqualTo(4);
        assertThat(items.get("rest-assured/01-first-request/theory-1").total()).as("a theory item carries no bugs")
                .isZero();
    }

    @Test
    void onlyTheOrdersItemsAreFinalProjectItems() {
        Map<String, CatalogItem> items = itemsById(realCatalog());

        assertThat(items.get(LESSON_08_EXERCISE_2).finalProject())
                .as("%s is a final project item", LESSON_08_EXERCISE_2).isTrue();
        assertThat(items.get(LESSON_08_EXERCISE_1).finalProject())
                .as("%s is not a final project item", LESSON_08_EXERCISE_1).isFalse();
    }

    @Test
    void theCourseHoldsThirtyThreeExerciseBugsAndThirteenFinalProjectBugs() {
        List<CatalogItem> exercises = realCatalog().lessons().stream().flatMap(lesson -> lesson.items().stream())
                .filter(item -> item.type().equals("exercise")).toList();

        int exerciseBugs = exercises.stream().filter(item -> !item.finalProject()).mapToInt(CatalogItem::total).sum();
        int finalProjectBugs = exercises.stream().filter(CatalogItem::finalProject).mapToInt(CatalogItem::total).sum();

        assertThat(exerciseBugs).as("bugs of the exercises that earn a claim").isEqualTo(33);
        assertThat(finalProjectBugs).as("bugs of the final project").isEqualTo(13);
    }

    @Test
    void everyItemIdOfTheRealCourseIsUnique() {
        List<String> ids = realCatalog().lessons().stream().flatMap(lesson -> lesson.items().stream())
                .map(CatalogItem::id).toList();

        assertThat(ids).as("item IDs over every lesson").doesNotHaveDuplicates();
    }

    @Test
    void everyLessonWithAClaimHasAnExerciseThatEarnsIt() {
        for (Lesson lesson : realCatalog().lessons()) {
            assertThat(lesson.items()).as(lesson.id() + " has an exercise that is not a final project item")
                    .anyMatch(item -> item.type().equals("exercise") && !item.finalProject());
        }
    }

    @Test
    void aBrokenLessonGivesOneWarningNamingItAndTheOthersAreStillRead(@TempDir Path repository) throws IOException {
        Files.createDirectories(repository.resolve(".mvn"));
        Path lessons = Files.createDirectories(repository.resolve("courses").resolve("demo").resolve("lessons"));
        Files.writeString(lessons.resolve("01-good.md"), lesson("demo/01-demo-lesson", 1));
        Files.writeString(lessons.resolve("02-broken.md"), "---\nid: [demo/02-demo-lesson\n---\n");

        LessonCatalog catalog = LessonCatalog.read(repository, warnings::add);

        assertThat(catalog.lessons()).extracting(Lesson::id).as("the lessons still read")
                .containsExactly("demo/01-demo-lesson");
        assertThat(warnings).as("warnings").singleElement().asString().contains("02-broken.md");
    }

    @Test
    void aLessonWithoutFrontMatterGivesOneWarning(@TempDir Path repository) throws IOException {
        Files.createDirectories(repository.resolve(".mvn"));
        Path lessons = Files.createDirectories(repository.resolve("courses").resolve("demo").resolve("lessons"));
        Files.writeString(lessons.resolve("01-plain.md"), "# A lesson with no front-matter\n");

        LessonCatalog catalog = LessonCatalog.read(repository, warnings::add);

        assertThat(catalog.lessons()).as("lessons").isEmpty();
        assertThat(warnings).as("warnings").singleElement().asString().contains("01-plain.md");
    }

    @Test
    void aLessonWithoutAClaimGivesOneWarning(@TempDir Path repository) throws IOException {
        Files.createDirectories(repository.resolve(".mvn"));
        Path lessons = Files.createDirectories(repository.resolve("courses").resolve("demo").resolve("lessons"));
        Files.writeString(lessons.resolve("01-no-claim.md"),
                lesson("demo/01-demo-lesson", 1).replace("claim: I can do it.\n", ""));

        LessonCatalog catalog = LessonCatalog.read(repository, warnings::add);

        assertThat(catalog.lessons()).as("lessons").isEmpty();
        assertThat(warnings).as("warnings").singleElement().asString().contains("01-no-claim.md").contains("claim");
    }

    @Test
    void noRepositoryRootGivesOneWarningAndAnEmptyCatalog(@TempDir Path folder) {
        LessonCatalog catalog = LessonCatalog.read(folder, warnings::add);

        assertThat(catalog.lessons()).as("lessons").isEmpty();
        assertThat(warnings).as("warnings").singleElement().asString().contains(folder.toString());
    }

    @Test
    void anItemsAliasesAreRead(@TempDir Path repository) throws IOException {
        Map<String, CatalogItem> items = itemsById(LessonCatalog.read(renamedLesson(repository), warnings::add));

        assertThat(items.get("demo/01-demo-lesson/exercise-1").aliases())
                .as("the old IDs of demo/01-demo-lesson/exercise-1")
                .containsExactly("demo/01-demo-lesson/exercise-0", "old/01-old-lesson/exercise-1");
    }

    @Test
    void aFinalProjectItemIsReadWithOnlyHiddenBugs(@TempDir Path repository) throws IOException {
        Map<String, CatalogItem> items = itemsById(LessonCatalog.read(renamedLesson(repository), warnings::add));

        assertThat(items.get("demo/01-demo-lesson/exercise-2"))
                .as("demo/01-demo-lesson/exercise-2: finalProject, visibleBugs, hiddenBugs")
                .extracting(CatalogItem::finalProject, CatalogItem::visibleBugs, CatalogItem::hiddenBugs)
                .containsExactly(true, 0, 4);
    }

    private static Path renamedLesson(Path repository) throws IOException {
        Files.createDirectories(repository.resolve(".mvn"));
        Path lessons = Files.createDirectories(repository.resolve("courses").resolve("demo").resolve("lessons"));
        Files.writeString(lessons.resolve("01-renamed.md"), """
                ---
                id: demo/01-demo-lesson
                course: demo
                order: 1
                title: Renamed
                claim: I can do it.
                items:
                  - id: demo/01-demo-lesson/exercise-1
                    type: exercise
                    aliases: [demo/01-demo-lesson/exercise-0, old/01-old-lesson/exercise-1]
                    visibleBugs: 3
                    hiddenBugs: 1
                  - id: demo/01-demo-lesson/exercise-2
                    type: exercise
                    finalProject: true
                    hiddenBugs: 4
                ---
                """);
        return repository;
    }

    private LessonCatalog realCatalog() {
        return LessonCatalog.read(Path.of("").toAbsolutePath(), warnings::add);
    }

    private static Map<String, CatalogItem> itemsById(LessonCatalog catalog) {
        return catalog.lessons().stream().flatMap(lesson -> lesson.items().stream())
                .collect(Collectors.toMap(CatalogItem::id, Function.identity()));
    }

    private static String lesson(String id, int order) {
        return """
                ---
                id: %s
                course: demo
                order: %d
                title: A lesson
                claim: I can do it.
                items:
                  - { id: %s/theory-1, type: theory }
                  - { id: %s/exercise-1, type: exercise, visibleBugs: 3, hiddenBugs: 1 }
                ---
                Body.
                """.formatted(id, order, id, id);
    }
}
