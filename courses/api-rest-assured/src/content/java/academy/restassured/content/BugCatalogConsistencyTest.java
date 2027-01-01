package academy.restassured.content;

import academy.shelf.bug.PlantedBug;
import academy.testkit.FrontMatter;
import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The planted-bug catalog, the Shelf bug registry, the list of bugs the Shelf does not serve yet
 * and the lesson front-matter agree (docs/testing/test-design/content-and-lessons.md). Each check
 * runs on the real course and on a broken copy that it must catch.
 */
class BugCatalogConsistencyTest {

    static final Path COURSE = RepoRoot.find().resolve("courses/api-rest-assured");
    static final Path CATALOG = RepoRoot.find().resolve(BugCatalog.FILE);
    static final Path UNSERVED = COURSE.resolve("src/content/resources/unserved-bugs.txt");
    static final Path LESSON_01 = COURSE.resolve("lessons/01-first-request.md");

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void theCatalogIsTheRegistryPlusTheUnservedList() {
        assertThat(CatalogConsistency.idsApart(catalog(), registry(), unserved())).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void aCatalogBugThatIsNeitherRegisteredNorListedIsReported() {
        List<PlantedBug> shorter = registry().stream().filter(bug -> bug != PlantedBug.LESSON_08_HIDDEN_BUG_1).toList();

        assertReportedOnce("lesson-08-hidden-bug-1", CatalogConsistency.idsApart(catalog(), shorter, unserved()));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void aRegisteredBugMissingFromTheCatalogIsReported(@TempDir Path folder) {
        BugCatalog shorter = BugCatalog.read(withoutLine(CATALOG, "| `lesson-01-missing-204`", folder));

        assertReportedOnce("lesson-01-missing-204", CatalogConsistency.idsApart(shorter, registry(), unserved()));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void aListedBugThatTheShelfImplementsIsReported(@TempDir Path folder) {
        UnservedList longer = UnservedList.read(
                unservedWithLine("lesson-01-missing-500 rest-assured/01-first-request/exercise-1", folder));

        assertReportedOnce("lesson-01-missing-500", CatalogConsistency.idsApart(catalog(), registry(), longer));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void aListedBugMissingFromTheCatalogIsReported(@TempDir Path folder) {
        UnservedList longer = UnservedList.read(unservedWithLine(
                "lesson-08-made-up rest-assured/08-maintainable-suites-and-final-project/exercise-1", folder));

        assertReportedOnce("lesson-08-made-up", CatalogConsistency.idsApart(catalog(), registry(), longer));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void everyRegisteredBugMatchesItsCatalogRow() {
        assertThat(CatalogConsistency.registeredAsCatalogued(catalog(), registry())).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void aRegisteredBugWithAnotherHintIsReported(@TempDir Path folder) {
        BugCatalog changed = BugCatalog.read(edited(CATALOG,
                "204 means success with no content. A missing book is not a success.", "204 means done.", folder));

        assertReportedOnce("lesson-01-missing-204", CatalogConsistency.registeredAsCatalogued(changed, registry()));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void everyListedBugHasItsCatalogItem() {
        assertThat(CatalogConsistency.listedAsCatalogued(catalog(), unserved())).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void aListedBugUnderAnotherItemIsReported(@TempDir Path folder) {
        UnservedList changed = UnservedList.read(unservedWithLine(
                "lesson-08-hidden-bug-1 rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1",
                folder));

        assertReportedOnce("lesson-08-hidden-bug-1", CatalogConsistency.listedAsCatalogued(catalog(), changed));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void everyFrontMatterCountEqualsTheCatalog() {
        assertThat(CatalogConsistency.frontMatterCounts(catalog(), lessons())).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-13")
    void aFrontMatterCountThatDiffersIsReported(@TempDir Path folder) {
        List<FrontMatter> changed = lessonsWith(FrontMatter.read(edited(LESSON_01, "visibleBugs: 3", "visibleBugs: 4",
                folder)));

        assertReportedOnce("rest-assured/01-first-request/exercise-1",
                CatalogConsistency.frontMatterCounts(catalog(), changed));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-22")
    void everyCatalogRowHasAnOriginSentence() {
        assertThat(CatalogConsistency.origins(catalog())).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-22")
    void aRowWithoutAnOriginIsReported(@TempDir Path folder) {
        BugCatalog changed = BugCatalog.read(edited(CATALOG,
                "The code takes the value out of an empty result without checking, and no handler turns that into 404",
                "", folder));

        assertReportedOnce("lesson-01-missing-500", CatalogConsistency.origins(changed));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-07")
    void everyExerciseHasEnoughBugs() {
        assertThat(CatalogConsistency.bugsPerExercise(catalog(), lessons())).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-07")
    void anExerciseWithTwoBugsIsReported(@TempDir Path folder) {
        Path once = withoutLine(CATALOG, "| `lesson-02-stock-as-string`", folder.resolve("once"));
        BugCatalog shorter = BugCatalog.read(
                withoutLine(once, "| `lesson-02-hidden-bug-1`", folder.resolve("twice")));

        assertReportedOnce("rest-assured/02-response-bodies/exercise-1",
                CatalogConsistency.bugsPerExercise(shorter, lessons()));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-07")
    void aFinalProjectItemWithAVisibleBugIsReported(@TempDir Path folder) {
        BugCatalog changed = BugCatalog.read(edited(CATALOG, "\"more than 50.00\" | (none) | yes |",
                "\"more than 50.00\" | (none) | no |", folder));

        assertReportedOnce("rest-assured/08-maintainable-suites-and-final-project/exercise-2",
                CatalogConsistency.bugsPerExercise(changed, lessons()));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-07")
    void aFinalProjectItemWithThreeBugsIsReported(@TempDir Path folder) {
        BugCatalog shorter = BugCatalog.read(withoutLine(CATALOG, "| `lesson-08-hidden-bug-5`", folder));

        assertReportedOnce("rest-assured/08-maintainable-suites-and-final-project/exercise-2",
                CatalogConsistency.bugsPerExercise(shorter, lessons()));
    }

    private static void assertReportedOnce(String name, List<String> findings) {
        assertThat(findings).as(() -> "one finding about " + name + ", found " + findings).hasSize(1);
        assertThat(findings.getFirst()).as(() -> "the finding names " + name + ": " + findings).contains(name);
    }

    private static BugCatalog catalog() {
        return BugCatalog.read(CATALOG);
    }

    private static UnservedList unserved() {
        return UnservedList.read(UNSERVED);
    }

    private static List<PlantedBug> registry() {
        return List.of(PlantedBug.values());
    }

    private static List<FrontMatter> lessons() {
        try (Stream<Path> files = Files.list(COURSE.resolve("lessons"))) {
            return files.filter(file -> file.getFileName().toString().endsWith(".md")).sorted()
                    .map(FrontMatter::read).toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot list the lessons of " + COURSE, unreadable);
        }
    }

    private static List<FrontMatter> lessonsWith(FrontMatter replacement) {
        String name = replacement.file().getFileName().toString();
        return lessons().stream()
                .map(lesson -> lesson.file().getFileName().toString().equals(name) ? replacement : lesson)
                .toList();
    }

    private static Path edited(Path original, String from, String to, Path folder) {
        String text = read(original);
        assertThat(text.split(Pattern.quote(from), -1).length - 1)
                .as(() -> "the fixture edit needs exactly one \"" + from + "\" in " + original).isEqualTo(1);
        return write(folder.resolve(original.getFileName()), text.replace(from, to));
    }

    private static Path unservedWithLine(String line, Path folder) {
        return write(folder.resolve(UNSERVED.getFileName()), read(UNSERVED).stripTrailing() + "\n" + line + "\n");
    }

    private static Path withoutLine(Path original, String start, Path folder) {
        List<String> kept = new ArrayList<>();
        for (String line : read(original).split("\\R", -1)) {
            if (!line.startsWith(start)) {
                kept.add(line);
            }
        }
        assertThat(read(original).split("\\R", -1).length - kept.size())
                .as(() -> "the fixture edit needs exactly one line that starts with \"" + start + "\" in " + original)
                .isEqualTo(1);
        return write(folder.resolve(original.getFileName()), String.join("\n", kept));
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read " + file, unreadable);
        }
    }

    private static Path write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            return Files.writeString(file, text);
        } catch (IOException unwritable) {
            throw new UncheckedIOException("Cannot write " + file, unwritable);
        }
    }
}
