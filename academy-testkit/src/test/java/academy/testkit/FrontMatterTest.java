package academy.testkit;

import academy.testkit.FrontMatter.Item;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

/** The lesson linter's reader of lesson front-matter, on the real course and on two broken files. */
class FrontMatterTest {

    static final Path LESSONS = Path.of("courses", "api-rest-assured", "lessons");
    static final Path MALFORMED = Path.of("academy-testkit", "src", "test", "resources", "lesson-fixtures",
            "malformed", "lessons", "01-malformed.md");
    static final String EXERCISE = "rest-assured/08-maintainable-suites-and-final-project/exercise-";

    final Path root = RepoRoot.find();

    @Test
    void everyLessonOfTheCourseReadsItsCourse() throws IOException {
        List<FrontMatter> lessons = lessonFiles().stream().map(FrontMatter::read).toList();

        assertThat(lessons).as("lessons read from %s", LESSONS).hasSize(8).allSatisfy(lesson ->
                assertThat(lesson.text("course")).as("course of %s", lesson.file()).contains("rest-assured"));
    }

    @Test
    void everyLessonOfTheCourseReadsItsItems() throws IOException {
        List<FrontMatter> lessons = lessonFiles().stream().map(FrontMatter::read).toList();

        assertThat(lessons).as("lessons read from %s", LESSONS)
                .allSatisfy(lesson -> assertThat(lesson.items()).as("items of %s", lesson.file()).isNotEmpty());
    }

    @Test
    void lessonEightReadsItsFinalProjectItems() {
        FrontMatter lesson = lessonEight();

        assertThat(lesson.items("exercise")).as("exercise items of lesson 08")
                .extracting(Item::id, Item::finalProject)
                .containsExactly(tuple(EXERCISE + "1", false), tuple(EXERCISE + "2", true),
                        tuple(EXERCISE + "3", true), tuple(EXERCISE + "4", true));
    }

    @Test
    void lessonEightsFrontMatterEndsOnLine49() {
        assertThat(lessonEight().lastLine()).as("line of the closing ---").isEqualTo(49);
    }

    @Test
    void frontMatterThatIsNotYamlIsReportedAtItsLessonLine() {
        assertThatThrownBy(() -> FrontMatter.read(root.resolve(MALFORMED)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("01-malformed.md line 3: the front-matter is not valid YAML");
    }

    @Test
    void aLessonWithoutFrontMatterSaysWhatTheFirstLineMustBe(@TempDir Path dir) throws IOException {
        Path lesson = Files.writeString(dir.resolve("01-no-front-matter.md"), "# 01 A lesson\n");

        assertThatThrownBy(() -> FrontMatter.read(lesson))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("01-no-front-matter.md line 1: a lesson starts with front-matter");
    }

    private FrontMatter lessonEight() {
        return FrontMatter.read(root.resolve(LESSONS).resolve("08-maintainable-suites-and-final-project.md"));
    }

    private List<Path> lessonFiles() throws IOException {
        try (Stream<Path> files = Files.list(root.resolve(LESSONS))) {
            return files.filter(file -> file.getFileName().toString().endsWith(".md")).sorted().toList();
        }
    }
}
