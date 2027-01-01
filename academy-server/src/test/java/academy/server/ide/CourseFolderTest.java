package academy.server.ide;

import academy.server.catalog.CatalogConfig;
import academy.server.catalog.Lesson;
import academy.server.catalog.LessonCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** A course ID names the one course folder of the clone the lesson catalog was read from. */
class CourseFolderTest {

    @TempDir
    Path computer;

    Path clone;

    @BeforeEach
    void testClone() {
        clone = CourseTree.in(computer);
    }

    @Test
    void theCatalogAndTheCourseFolderReadTheSameClone() {
        MockEnvironment environment = new MockEnvironment().withProperty(CatalogConfig.REPOSITORY, clone.toString());

        LessonCatalog catalog = new CatalogConfig().lessonCatalog(environment);
        CourseFolder courses = new CourseFolder(CourseFolder.start(environment), catalog);

        assertThat(catalog.lessons()).extracting(Lesson::id).as("the lessons the catalog read")
                .containsExactly("demo/01-demo");
        assertThat(courses.folderOf(CourseTree.COURSE)).as("the course folder found in the same clone")
                .hasValue(CourseTree.courseFolder(clone));
    }

    @Test
    void withNoRepositorySetTheLookupStartsInTheWorkingFolder() {
        Path workingFolder = Path.of(System.getProperty("user.dir"));

        assertThat(CourseFolder.start(new MockEnvironment())).as("the start with no repository set")
                .isEqualTo(workingFolder);
        assertThat(CourseFolder.start(new MockEnvironment().withProperty(CatalogConfig.REPOSITORY, "  ")))
                .as("the start with a blank repository").isEqualTo(workingFolder);
        assertThat(CourseFolder.start(new MockEnvironment().withProperty(CatalogConfig.REPOSITORY, "bad\u0000path")))
                .as("the start with a repository that is no path").isEqualTo(workingFolder);
    }

    @Test
    void theRepositoryIsReadWithoutTheSpacesAroundIt() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(CatalogConfig.REPOSITORY, " " + clone + " ");

        assertThat(CourseFolder.start(environment)).isEqualTo(clone);
    }

    @Test
    void aCourseTheCatalogDoesNotKnowHasNoFolder() {
        CourseFolder courses = new CourseFolder(clone, catalogOf(clone));

        assertThat(courses.folderOf("nope")).as("the folder of course \"nope\"").isEmpty();
        assertThat(courses.folderOf("")).as("the folder of an empty course ID").isEmpty();
    }

    @Test
    void noFolderHoldingTheCoursesLessonsGivesNoFolder() throws IOException {
        LessonCatalog catalog = catalogOf(clone);
        Files.delete(CourseTree.courseFolder(clone).resolve("lessons/01-demo.md"));

        assertThat(new CourseFolder(clone, catalog).folderOf(CourseTree.COURSE)).isEmpty();
    }

    @Test
    void twoFoldersHoldingTheCoursesLessonsGiveNoFolder() throws IOException {
        Path copy = clone.resolve("courses/demo-copy/lessons/01-demo.md");
        Files.createDirectories(copy.getParent());
        Files.copy(CourseTree.courseFolder(clone).resolve("lessons/01-demo.md"), copy);

        assertThat(new CourseFolder(clone, catalogOf(clone)).folderOf(CourseTree.COURSE)).isEmpty();
    }

    @Test
    void aStartOutsideAnyCloneGivesNoFolder() throws IOException {
        Path elsewhere = Files.createDirectories(computer.resolve("elsewhere"));

        assertThat(new CourseFolder(elsewhere, catalogOf(clone)).folderOf(CourseTree.COURSE)).isEmpty();
    }

    @Test
    void aCloneWithoutACoursesFolderGivesNoFolder() throws IOException {
        Path bare = Files.createDirectories(computer.resolve("bare/.mvn")).getParent();

        assertThat(new CourseFolder(bare, catalogOf(clone)).folderOf(CourseTree.COURSE)).isEmpty();
    }

    private static LessonCatalog catalogOf(Path clone) {
        return LessonCatalog.read(clone, warning -> {
        });
    }
}
