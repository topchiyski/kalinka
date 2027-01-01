package academy.server.page;

import academy.server.Learner;
import academy.server.RawHttp;
import academy.server.ide.PageOpenerSeam;
import academy.server.ide.SeenLaunch;
import academy.server.ide.SeenLaunches;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Open in IDE on a lesson page (frontend spec TEST-CONDITION-FRONTEND-17, screen contract spec
 * TEST-CONDITION-CONTRACT-12): the button, its help, and the page's own route through the server's real opener, which
 * opens the place the exercise locator found and nothing a request names. The clone is a small one of the test's own:
 * exercise 1 has a test file, exercise 2 has none. The computer says it is a Mac, whatever it is.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PageOpenerSeam.class)
class OpenInIdePageTest {

    private static final String LESSON = "/lessons/demo/01-demo";
    private static final String OPEN_ONE = LESSON + "/exercises/1/open";
    private static final String OPEN_TWO = LESSON + "/exercises/2/open";
    private static final String TEST_FILE = "courses/demo-course/src/test/java/demo/FirstTest.java";
    private static final String COPY_LINE = "<code>FirstTest.java:8</code>";
    private static final List<String> LESSON_FILE = List.of(
            "---",
            "id: demo/01-demo",
            "course: demo",
            "order: 1",
            "title: A demo lesson",
            "claim: I can open a file in my IDE.",
            "items:",
            "  - id: demo/01-demo/exercise-1",
            "    type: exercise",
            "    visibleBugs: 3",
            "    hiddenBugs: 1",
            "  - id: demo/01-demo/exercise-2",
            "    type: exercise",
            "    visibleBugs: 3",
            "    hiddenBugs: 1",
            "---",
            "The lesson text.");
    private static final List<String> EXERCISE_FILE = List.of(
            "package demo;",
            "",
            "class FirstTest {",
            "",
            "    @Lesson(\"demo/01-demo/exercise-1\")",
            "    void theFirstTest() {",
            "        // Prediction for lesson 01: name three wrong answers.",
            "        // TODO: write the test for the requirement above.",
            "    }",
            "}");

    @TempDir
    static Path home;

    @TempDir
    static Path clone;

    /** The test's own academy home and clone, never the learner's, and a computer that says it is a Mac. */
    @DynamicPropertySource
    static void computer(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
        registry.add("academy.repository", () -> clone.toString());
        registry.add("os.name", () -> "Mac OS X");
    }

    @LocalServerPort
    int port;

    @Autowired
    SeenLaunches seen;

    @BeforeAll
    static void writeTheClone() throws IOException {
        Files.createDirectories(clone.resolve(".mvn"));
        write("courses/demo-course/lessons/01-demo.md", LESSON_FILE);
        write(TEST_FILE, EXERCISE_FILE);
    }

    @BeforeEach
    void forgetEarlierLaunches() {
        seen.reset();
    }

    /** The button posts to the page's own route, with the header the server asks for. */
    @Test
    void theButtonPostsToThePagesOwnRouteWithTheClientHeader() {
        String page = Learner.get(port, LESSON);

        assertThat(page).as("the button's words").contains(">Open in IDE</button>");
        assertThat(buttons(page)).as("one button, for the one exercise with a place").singleElement().asString()
                .contains("hx-post=\"" + OPEN_ONE + "\"")
                .contains("hx-headers='{\"X-Academy-Client\":\"academy-page\"}'")
                .contains("hx-disabled-elt=\"this\"");
    }

    /** The button puts the outcome in its exercise's own area, which a screen reader reads out. */
    @Test
    void theButtonPutsTheOutcomeInItsExercisesOwnArea() {
        String page = Learner.get(port, LESSON);

        assertThat(buttons(page)).as("the area the answer goes into").singleElement().asString()
                .contains("hx-target=\"#open-outcome-1\"");
        assertThat(tags(page, "div")).as("exercise 1's outcome area, a live region")
                .anySatisfy(area -> assertThat(area).as("one div tag")
                        .contains("id=\"open-outcome-1\"").contains("aria-live=\"polite\""));
    }

    /** The help under the button names both IDEs' keys for this computer's system, a Mac here. */
    @Test
    void theHelpNamesBothIdesKeysForTheSystem() {
        String page = Learner.get(port, LESSON);

        assertThat(page).as("the help's summary").contains("<summary>Didn&#39;t open?</summary>");
        assertThat(page).as("what to do with the copy line")
                .contains(">Copy the file name and line above, press Go to File in your IDE and paste them there.<");
        assertThat(page).as("the keys of both IDEs on a Mac").contains(">IntelliJ IDEA: Cmd+Shift+O<")
                .contains(">Visual Studio Code: Cmd+P<").doesNotContain("Ctrl+");
    }

    /** An exercise with no place has no button and no help. */
    @Test
    void anExerciseWithNoPlaceHasNoButtonAndNoHelp() {
        String page = Learner.get(port, LESSON);

        assertThat(page).as("control: exercise 2 is on the page").contains(">Exercise 2<");
        assertThat(tags(page, "details")).as("one help, for the one exercise with a place").hasSize(1);
        assertThat(page).as("nothing to press for exercise 2").doesNotContain(OPEN_TWO)
                .doesNotContain("open-outcome-2");
    }

    /** The page and the outcome hold no form, no input and no template attribute. */
    @Test
    void thePageAndTheOutcomeHoldNoFormAndNoInput() {
        seen.answerExitCode();

        String page = Learner.get(port, LESSON);
        String outcome = Learner.post(port, OPEN_ONE, "").body();

        assertThat(page + outcome).as("control: the button and the outcome are there").contains("<button")
                .contains(COPY_LINE);
        assertThat(page + outcome).as("a button is the only way to send, and every template attribute was read")
                .doesNotContain("<form").doesNotContain("<input").doesNotContain("th:");
    }

    /** A press opens the exercise's file at its line, and the page adds nothing. */
    @Test
    void aPressOpensTheExercisesFileAtItsLine() throws IOException {
        HttpResponse<String> answer = Learner.post(port, OPEN_ONE, "");

        assertThat(answer.statusCode()).as("200, so htmx swaps the empty answer in and an earlier failure goes")
                .isEqualTo(200);
        assertThat(answer.body()).as("the file opened: nothing to add").isBlank();
        assertThat(seen.launches()).as("one launch, of the place the locator found").containsExactly(thePlaceOpened());
    }

    /** An IDE that is still starting shows one line naming it, and nothing else. */
    @Test
    void anIdeThatIsStillStartingShowsOneLineNamingIt() throws IOException {
        seen.answerStarting();

        HttpResponse<String> answer = Learner.post(port, OPEN_ONE, "");

        assertThat(answer.statusCode()).as("200, so htmx swaps the line in").isEqualTo(200);
        assertThat(answer.body().strip()).as("the one line, naming the IDE that was asked, and nothing else").isEqualTo(
                "<p class=\"open-starting\">Starting IntelliJ IDEA. This can take a few minutes.</p>");
        assertThat(seen.launches()).as("one launch, of the place the locator found").containsExactly(thePlaceOpened());
    }

    /** An IDE that stopped shows why, the copy line and that IDE's keys. */
    @Test
    void anIdeThatStoppedShowsTheReasonTheCopyLineAndItsKeys() {
        seen.answerExitCode();

        String outcome = Learner.post(port, OPEN_ONE, "").body();

        assertThat(outcome).as("the reason").contains(">The IDE stopped before it opened the file. Start it yourself"
                + " and press the button again, or open the file by hand:<");
        assertThat(outcome).as("the copy line").contains(COPY_LINE);
        assertThat(outcome).as("the lead words of the keys").contains(">Press Go to File in your IDE, then paste the"
                + " line.<");
        assertThat(outcome).as("the keys of the IDE that was asked, on a Mac, and no other's")
                .contains(">IntelliJ IDEA: Cmd+Shift+O<").doesNotContain("Visual Studio Code");
    }

    /** An IDE that did not start shows why, the copy line and that IDE's keys. */
    @Test
    void anIdeThatDidNotStartShowsTheReasonTheCopyLineAndItsKeys() {
        seen.answerLaunchError();

        String outcome = Learner.post(port, OPEN_ONE, "").body();

        assertThat(outcome).as("the reason").contains(">The IDE did not start. Start it yourself and press the button"
                + " again, or open the file by hand:<");
        assertThat(outcome).as("the copy line").contains(COPY_LINE);
        assertThat(outcome).as("the keys of the IDE that was asked, on a Mac, and no other's")
                .contains(">IntelliJ IDEA: Cmd+Shift+O<").doesNotContain("Visual Studio Code");
    }

    /** A failure names the file and the line, and no folder of this computer. */
    @Test
    void aFailureShowsNoFolderOfThisComputer() {
        seen.answerLaunchError();

        String outcome = Learner.post(port, OPEN_ONE, "").body();

        assertThat(outcome).as("control: the failure is shown").contains(COPY_LINE);
        assertThat(outcome).as("a file name and a line, never a folder").doesNotContain("src/test/java")
                .doesNotContain(clone.getFileName().toString());
    }

    /** A request that names another file, line or IDE still opens the place the locator found. */
    @Test
    void aRequestThatNamesAnotherFileStillOpensTheExercisesPlace() throws IOException {
        String query = "?file=courses/demo-course/lessons/01-demo.md&path=pom.xml&line=1&ide=vscode";
        String body = "{\"course\":\"demo\",\"file\":\"lessons/01-demo.md\",\"line\":1,\"ide\":\"vscode\"}";

        HttpResponse<String> answer = Learner.post(port, OPEN_ONE + query, body);

        assertThat(answer.statusCode()).as("the page's route answers").isEqualTo(200);
        assertThat(seen.launches()).as("the route reads no file, line or IDE from a request")
                .containsExactly(thePlaceOpened());
    }

    /** An exercise with no place opens nothing and says so. */
    @Test
    void anExerciseWithNoPlaceOpensNothingAndSaysSo() {
        HttpResponse<String> answer = Learner.post(port, OPEN_TWO, "");

        assertThat(answer.statusCode()).as("exercise 2 is an exercise of the lesson").isEqualTo(200);
        assertThat(answer.body()).as("why nothing opened")
                .contains(">Kalinka did not find one test file for this exercise, so it opened nothing.")
                .doesNotContain("<code>");
        assertThat(seen.launches()).as("no place, so no launch").isEmpty();
    }

    /** An address that names no exercise of a lesson answers 404 and opens nothing. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/lessons/demo/99-no-such-lesson/exercises/1/open",
        "/lessons/no-such-course/01-demo/exercises/1/open", LESSON + "/exercises/99/open",
        LESSON + "/exercises/0/open", LESSON + "/exercises/01/open", LESSON + "/exercises/abc/open"})
    void anAddressThatNamesNoExerciseAnswers404AndOpensNothing(String address) {
        HttpResponse<String> control = Learner.post(port, OPEN_ONE, "");
        seen.reset();

        HttpResponse<String> answer = Learner.post(port, address, "");

        assertThat(control.statusCode()).as("control: exercise 1's own address answers").isEqualTo(200);
        assertThat(answer.statusCode()).as("POST %s", address).isEqualTo(404);
        assertThat(seen.launches()).as("no exercise, so no launch").isEmpty();
    }

    /** Only a POST opens a file. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"GET", "HEAD", "PUT"})
    void onlyAPostOpensAFile(String method) throws IOException {
        RawHttp.Response answer = new RawHttp(port).send(method, OPEN_ONE, "Origin: http://localhost:" + port,
                "X-Academy-Client: academy-page");

        assertThat(answer.status()).as("%s on the open address", method).isEqualTo(405);
        assertThat(seen.launches()).as("%s opens nothing", method).isEmpty();
    }

    // IntelliJ IDEA's own arguments: the line, then the file's real path on this computer.
    private static SeenLaunch thePlaceOpened() throws IOException {
        return new SeenLaunch("idea64.exe",
                List.of("--line", "8", clone.resolve(TEST_FILE).toRealPath().toString()));
    }

    private static List<String> buttons(String page) {
        return tags(page, "button");
    }

    private static List<String> tags(String page, String name) {
        return Pattern.compile("<" + name + "[^>]*>").matcher(page).results().map(MatchResult::group).toList();
    }

    private static void write(String path, List<String> lines) throws IOException {
        Path file = clone.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, lines);
    }
}
