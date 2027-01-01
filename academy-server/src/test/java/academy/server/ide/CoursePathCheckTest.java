package academy.server.ide;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The path checks on the test computer's course folder, beyond the cases the security test names. */
class CoursePathCheckTest {

    @TempDir
    Path computer;

    Path course;

    @BeforeEach
    void testCourse() {
        course = CourseTree.courseFolder(CourseTree.in(computer));
    }

    @Test
    void aCourseFileIsOpenableAtItsRealPath() throws IOException {
        FileCheck check = CoursePathCheck.check(course, CourseTree.TEST_FILE, 3);

        assertThat(check).isEqualTo(new OpenableFile(course.resolve(CourseTree.TEST_FILE).toRealPath(),
                CourseTree.TEST_FILE, 3));
    }

    @Test
    void theFirstAndTheLastLineAreInRange() {
        assertThat(CoursePathCheck.check(course, CourseTree.TEST_FILE, 1)).as("line 1")
                .isInstanceOf(OpenableFile.class);
        assertThat(CoursePathCheck.check(course, CourseTree.TEST_FILE, CourseTree.TEST_LINES)).as("the last line")
                .isInstanceOf(OpenableFile.class);
    }

    @Test
    void aLastLineWithNoLineEndStillCounts() throws IOException {
        Files.writeString(course.resolve("unended.md"), "one\ntwo");

        assertThat(CoursePathCheck.check(course, "unended.md", 2)).as("line 2, the last line, with no line end")
                .isInstanceOf(OpenableFile.class);
        assertThat(CoursePathCheck.check(course, "unended.md", 3)).as("line 3, after the last line")
                .isEqualTo(new Refusal(Reason.LINE_OUT_OF_RANGE));
    }

    @Test
    void anEmptyFileHasNoLineToOpen() throws IOException {
        Files.writeString(course.resolve("empty.md"), "");

        assertThat(CoursePathCheck.check(course, "empty.md", 1)).isEqualTo(new Refusal(Reason.LINE_OUT_OF_RANGE));
    }

    @Test
    void lettersOfOtherAlphabetsAreAllowed() throws IOException {
        Path lesson = course.resolve("Папка с пробелом/Урок_1-тест.java");
        Files.createDirectories(lesson.getParent());
        Files.writeString(lesson, "class Lesson {}\n");

        FileCheck check = CoursePathCheck.check(course, "Папка с пробелом/Урок_1-тест.java", 1);

        assertThat(check).isEqualTo(new OpenableFile(lesson.toRealPath(), "Папка с пробелом/Урок_1-тест.java", 1));
    }

    @Test
    void charactersOutsideThePlainSetAreRefused() {
        for (String file : List.of("no\"tes.md", "no'tes.md", "no%20tes.md", "no*tes.md", "no?tes.md", "no<tes.md",
                "no>tes.md", "no|tes.md", "no~tes.md", "no$tes.md", "notes․md")) {
            assertThat(CoursePathCheck.check(course, file, 1)).as(file).isEqualTo(new Refusal(Reason.OUTSIDE_COURSE));
        }
    }

    @Test
    void anEmptyOrDoubledSegmentIsRefused() {
        for (String file : List.of("", "/", "src//test/java/demo/FirstTest.java", "notes.md/")) {
            assertThat(CoursePathCheck.check(course, file, 1)).as("\"%s\"", file)
                    .isEqualTo(new Refusal(Reason.OUTSIDE_COURSE));
        }
    }

    @Test
    void aDeviceNameBeforeSpacesAndAnExtensionIsRefused() {
        assertThat(CoursePathCheck.check(course, "CON .md", 1)).as("CON .md")
                .isEqualTo(new Refusal(Reason.OUTSIDE_COURSE));
        assertThat(CoursePathCheck.check(course, "lpt1.java", 1)).as("lpt1.java")
                .isEqualTo(new Refusal(Reason.OUTSIDE_COURSE));
    }

    @Test
    void aNameThatOnlyStartsLikeADeviceIsAllowed() throws IOException {
        for (String file : List.of("COM10.md", "CONSOLE.md", "Nulls.java", "lpt.md")) {
            Files.writeString(course.resolve(file), "one\n");

            assertThat(CoursePathCheck.check(course, file, 1)).as(file).isInstanceOf(OpenableFile.class);
        }
    }

    @Test
    void aTargetFolderDeeperDownIsRefused() throws IOException {
        Path built = course.resolve("module/TARGET/Built.java");
        Files.createDirectories(built.getParent());
        Files.writeString(built, "one\n");

        assertThat(CoursePathCheck.check(course, "module/TARGET/Built.java", 1))
                .isEqualTo(new Refusal(Reason.NOT_ALLOWED_TYPE));
    }

    @Test
    void aFolderNamedLikeASourceFileIsRefused() throws IOException {
        Files.createDirectories(course.resolve("folder.java"));

        assertThat(CoursePathCheck.check(course, "folder.java", 1)).isEqualTo(new Refusal(Reason.NOT_ALLOWED_TYPE));
    }

    @Test
    void anUppercaseOrLongerEndingIsNotAnAllowedType() throws IOException {
        Files.writeString(course.resolve("Shout.JAVA"), "one\n");
        Files.writeString(course.resolve("notes.mdx"), "one\n");

        assertThat(CoursePathCheck.check(course, "Shout.JAVA", 1)).as("Shout.JAVA")
                .isEqualTo(new Refusal(Reason.NOT_ALLOWED_TYPE));
        assertThat(CoursePathCheck.check(course, "notes.mdx", 1)).as("notes.mdx")
                .isEqualTo(new Refusal(Reason.NOT_ALLOWED_TYPE));
    }

    @Test
    void aCourseFolderThatIsGoneHasNoSuchFile() {
        Path gone = computer.resolve("gone");

        assertThat(CoursePathCheck.check(gone, "notes.md", 1)).isEqualTo(new Refusal(Reason.NO_SUCH_FILE));
    }
}
