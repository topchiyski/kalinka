package academy.server.ide;

import academy.server.catalog.LessonCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The opener turns a checked request and a found IDE into one launch, one answer and one log line. */
class IdeOpenerTest {

    @TempDir
    Path computer;

    Path clone;
    Path course;
    CourseFolder courses;
    RecordingLauncher launcher = new RecordingLauncher();
    List<String> logLines = new ArrayList<>();

    @BeforeEach
    void testComputer() {
        clone = CourseTree.in(computer);
        course = CourseTree.courseFolder(clone);
        courses = new CourseFolder(clone, LessonCatalog.read(clone, warning -> {
        }));
    }

    @Test
    void anOpenedLaunchAnswersOpenedWithTheFileNameAndLine() {
        OpenAnswer answer = opener(intellijRunning()).open(request(CourseTree.TEST_FILE, 3, Optional.empty()));

        assertThat(answer).isEqualTo(new OpenAnswer("opened", Optional.empty(), "intellij",
                Optional.of("FirstTest.java"), Optional.of(3)));
    }

    @Test
    void theLaunchGivesTheIdeTheLineAndTheAbsolutePathInTheCourseFolder() throws IOException {
        opener(intellijRunning()).open(request(CourseTree.TEST_FILE, 3, Optional.empty()));

        assertThat(launcher.calls()).containsExactly(new LauncherCall(
                computer.resolve(CourseTree.INTELLIJ_PROGRAM).toRealPath(),
                List.of("--line", "3", course.resolve(CourseTree.TEST_FILE).toRealPath().toString()),
                course));
    }

    @Test
    void aLaunchStillRunningAnswersStarting() {
        launcher.answer(LaunchOutcome.STARTING);

        OpenAnswer answer = opener(intellijRunning()).open(request(CourseTree.TEST_FILE, 3, Optional.empty()));

        assertThat(answer.result()).as("result").isEqualTo("starting");
        assertThat(answer.reason()).as("reason").isEmpty();
    }

    @Test
    void anotherExitCodeAnswersFailedWithExitCode() {
        launcher.answer(LaunchOutcome.EXIT_CODE);

        OpenAnswer answer = opener(intellijRunning()).open(request(CourseTree.TEST_FILE, 3, Optional.empty()));

        assertThat(answer).isEqualTo(new OpenAnswer("failed", Optional.of("exit-code"), "intellij",
                Optional.of("FirstTest.java"), Optional.of(3)));
    }

    @Test
    void aProgramThatDidNotStartAnswersFailedWithLaunchError() {
        launcher.answer(LaunchOutcome.LAUNCH_ERROR);

        OpenAnswer answer = opener(intellijRunning()).open(request(CourseTree.TEST_FILE, 3, Optional.empty()));

        assertThat(answer.result()).as("result").isEqualTo("failed");
        assertThat(answer.reason()).as("reason").hasValue("launch-error");
    }

    @Test
    void withNoIdeTheAnswerKeepsTheFileForTheCopyLine() {
        OpenAnswer answer = opener(nothingInstalled()).open(request(CourseTree.TEST_FILE, 3, Optional.empty()));

        assertThat(answer).as("the answer with no IDE").isEqualTo(new OpenAnswer("failed",
                Optional.of("no-ide-found"), "none", Optional.of("FirstTest.java"), Optional.of(3)));
        assertThat(launcher.calls()).as("launches with no IDE").isEmpty();
    }

    @Test
    void anIdeTheRequestNamesIsTheOneLaunched() throws IOException {
        Path program = computer.resolve(CourseTree.VISUAL_STUDIO_CODE_PROGRAM).toRealPath();
        String file = course.resolve(CourseTree.TEST_FILE).toRealPath().toString();

        OpenAnswer answer = opener(intellijRunning()).open(request(CourseTree.TEST_FILE, 7, Optional.of("vscode")));

        assertThat(answer.ide()).as("the IDE in the answer").isEqualTo("vscode");
        assertThat(launcher.calls()).as("the launch of the IDE the request names")
                .containsExactly(new LauncherCall(program, List.of("--goto", file + ":7"), course));
    }

    @Test
    void anIdeNameNoTableKnowsFindsNoIde() {
        OpenAnswer answer = opener(intellijRunning()).open(request(CourseTree.TEST_FILE, 3, Optional.of("eclipse")));

        assertThat(answer.reason()).as("reason for the IDE name \"eclipse\"").hasValue("no-ide-found");
        assertThat(launcher.calls()).as("launches for the IDE name \"eclipse\"").isEmpty();
    }

    @Test
    void eachRequestGetsOneLogLineWithTheCoursePath() {
        opener(intellijRunning()).open(request(CourseTree.TEST_FILE, 3, Optional.empty()));

        assertThat(logLines).containsExactly("open in IDE: result opened, reason none, IDE intellij, file "
                + CourseTree.TEST_FILE);
    }

    @Test
    void aRefusedRequestLogsNoPathItWasGiven() {
        String absolute = course.resolve("notes.md").toAbsolutePath().toString();

        opener(intellijRunning()).open(request(absolute, 1, Optional.empty()));

        assertThat(logLines).containsExactly("open in IDE: result failed, reason outside-course, IDE none, file "
                + "(not checked)");
    }

    @Test
    void anUnknownCourseIsLoggedAsNotACourse() {
        opener(intellijRunning()).open(new OpenRequest("nope", "notes.md", 1, Optional.empty()));

        assertThat(logLines).containsExactly("open in IDE: result failed, reason not-a-course, IDE none, file "
                + "(not checked)");
    }

    @Test
    void theHomePathInALoggedValueBecomesATilde() {
        // A course path never holds the home path; a home named "demo" shows the replacement on one that does.
        IdeOpener opener = new IdeOpener(courses, intellijRunning(), launcher, Path.of("demo"), logLines::add);

        opener.open(request(CourseTree.TEST_FILE, 3, Optional.empty()));

        assertThat(logLines).singleElement().asString().endsWith("file src/test/java/~/FirstTest.java");
    }

    @Test
    void aLoggedValueKeepsOnlyPrintableAscii() throws IOException {
        Path lesson = course.resolve("Урок.java");
        Files.writeString(lesson, "class Lesson {}\n");

        opener(intellijRunning()).open(request("Урок.java", 1, Optional.empty()));

        assertThat(logLines).singleElement().asString().endsWith("file ????.java");
    }

    private IdeOpener opener(IdeFinder finder) {
        return new IdeOpener(courses, finder, launcher, computer.resolve("home"), logLines::add);
    }

    private IdeFinder intellijRunning() {
        RunningProgram intellij = new RunningProgram(computer.resolve(CourseTree.INTELLIJ_PROGRAM),
                Instant.parse("2026-12-13T09:00:00Z"));
        InstallRoots roots = new InstallRoots(Map.of("LOCALAPPDATA", computer.resolve("local")));
        return new IdeFinder(IdeTable.ENTRIES, OperatingSystem.WINDOWS, () -> List.of(intellij), roots);
    }

    private static IdeFinder nothingInstalled() {
        return new IdeFinder(IdeTable.ENTRIES, OperatingSystem.WINDOWS, List::of, new InstallRoots(Map.of()));
    }

    private static OpenRequest request(String file, int line, Optional<String> ide) {
        return new OpenRequest(CourseTree.COURSE, file, line, ide);
    }
}
