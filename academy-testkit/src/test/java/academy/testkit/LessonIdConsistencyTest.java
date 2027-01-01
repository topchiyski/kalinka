package academy.testkit;

import academy.testkit.DocsChecker.Finding;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lesson IDs (docs/testing/test-design/content-and-lessons.md#lesson-ids). The checks scan
 * {@code courses/} only. {@link RealCourse} runs them on the course; {@link Checks} proves each
 * one fails on a copy of a fixture course with one edit.
 */
class LessonIdConsistencyTest {

    static final String COURSE = "courses/api-rest-assured";
    static final String PUBLISHED = "academy-testkit/src/test/resources/published-lesson-ids.txt";
    static final String FIXTURE = "academy-testkit/src/test/resources/lesson-fixtures/good";
    static final String LESSON = "lessons/01-fixture-lesson.md";
    static final String EXAMPLES = "src/test/java/academy/fixture/lesson01/FixtureExamplesTest.java";
    static final String CATALOG = "authoring/planted-bug-catalog.md";
    static final String FIXTURE_PUBLISHED = "published-lesson-ids.txt";
    static final String MISTAKE_1 = "  - { id: fixture/01-fixture-lesson/common-mistake-1, type: common-mistake }";
    static final String MISTAKE_2 = "  - { id: fixture/01-fixture-lesson/common-mistake-2, type: common-mistake }";

    @Nested
    class RealCourse {

        final Path root = RepoRoot.find();
        final LessonIds ids = new LessonIds(root.resolve(COURSE), Ledger.read(root.resolve(PUBLISHED)));

        @Test
        @TestCase("TEST-CONDITION-CONTENT-02")
        void everyLessonValueIsAnItemOfItsLesson() {
            assertThat(ids.lessonValuesAreItems()).as("@Lesson values that are no item").isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-03")
        void everyIdIsDefinedOnce() {
            assertThat(ids.idsAreUnique()).as("IDs defined more than once").isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-04")
        void noIdThatWasOnMainHasDisappeared() {
            assertThat(ids.publishedIdsRemain()).as("IDs gone from the course or missing from %s", PUBLISHED)
                    .isEmpty();
        }
    }

    @Nested
    class Checks {

        @TempDir
        Path course;

        @BeforeEach
        void copyGoodFixture() throws IOException {
            Path source = RepoRoot.find().resolve(FIXTURE);
            try (Stream<Path> walk = Files.walk(source)) {
                walk.forEach(path -> copy(path, course.resolve(source.relativize(path).toString())));
            }
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-02")
        void everyLessonValueOfTheFixtureIsAnItem() {
            assertThat(ids().lessonValuesAreItems()).isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-03")
        void everyIdOfTheFixtureIsDefinedOnce() {
            assertThat(ids().idsAreUnique()).isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-04")
        void everyPublishedIdOfTheFixtureRemains() {
            assertThat(ids().publishedIdsRemain()).isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-02")
        void aLessonValueThatNoItemListsFails() {
            replace(EXAMPLES, "@Lesson(\"fixture/01-fixture-lesson/example-1\")",
                    "@Lesson(\"fixture/01-fixture-lesson/example-9\")");

            assertThat(ids().lessonValuesAreItems()).extracting(Finding::key)
                    .containsExactly("fixture/01-fixture-lesson/example-9");
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-03")
        void anItemIdDefinedTwiceFails() {
            replace(LESSON, MISTAKE_1 + "\n", MISTAKE_1 + "\n" + MISTAKE_1 + "\n");

            assertThat(ids().idsAreUnique()).extracting(Finding::key)
                    .containsExactly("fixture/01-fixture-lesson/common-mistake-1");
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-03")
        void aBugIdDefinedTwiceFails() {
            replace(CATALOG, "| `fixture-01-missing-204` |", "| `fixture-01-missing-500` |");

            assertThat(ids().idsAreUnique()).extracting(Finding::key).containsExactly("fixture-01-missing-500");
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-04")
        void aRenamedIdWithoutAnAliasFails() {
            replace(LESSON, MISTAKE_1, MISTAKE_2);
            replace(FIXTURE_PUBLISHED, "fixture/01-fixture-lesson/common-mistake-1\n",
                    "fixture/01-fixture-lesson/common-mistake-1\nfixture/01-fixture-lesson/common-mistake-2\n");

            assertThat(ids().publishedIdsRemain()).extracting(Finding::key)
                    .containsExactly("fixture/01-fixture-lesson/common-mistake-1");
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-04")
        void aRenamedIdWithItsOldIdUnderAliasesPasses() {
            replace(LESSON, MISTAKE_1, "  - { id: fixture/01-fixture-lesson/common-mistake-2, type: common-mistake, "
                    + "aliases: [fixture/01-fixture-lesson/common-mistake-1] }");
            replace(FIXTURE_PUBLISHED, "fixture/01-fixture-lesson/common-mistake-1\n",
                    "fixture/01-fixture-lesson/common-mistake-1\nfixture/01-fixture-lesson/common-mistake-2\n");

            assertThat(ids().publishedIdsRemain()).isEmpty();
        }

        @Test
        @TestCase("TEST-CONDITION-CONTENT-04")
        void aNewIdMissingFromThePublishedListFails() {
            replace(LESSON, MISTAKE_1 + "\n", MISTAKE_1 + "\n" + MISTAKE_2 + "\n");

            assertThat(ids().publishedIdsRemain()).extracting(Finding::key)
                    .containsExactly("fixture/01-fixture-lesson/common-mistake-2");
        }

        private LessonIds ids() {
            return new LessonIds(course, Ledger.read(course.resolve(FIXTURE_PUBLISHED)));
        }

        private void replace(String file, String from, String to) {
            Path path = course.resolve(file);
            try {
                String text = Files.readString(path).replace("\r\n", "\n");
                assertThat(text).as("fixture %s contains the text to replace", file).contains(from);
                Files.writeString(path, text.replace(from, to));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }

        private static void copy(Path from, Path to) {
            try {
                if (Files.isDirectory(from)) {
                    Files.createDirectories(to);
                } else {
                    Files.copy(from, to);
                }
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
