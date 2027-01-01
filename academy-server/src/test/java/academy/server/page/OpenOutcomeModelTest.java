package academy.server.page;

import academy.server.ide.OpenAnswer;
import academy.server.page.OpenOutcomeModel.Failure;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.ResourceBundle;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a lesson page adds after a press on Open in IDE, the lesson page's half of the outcome condition (screen
 * contract spec TEST-CONDITION-CONTRACT-12, which stays pending until Results shows the same outcome): nothing when the
 * file opened, one line that names the IDE while it is starting, otherwise the reason, the copy line and the Go to File
 * keys of the IDE for the computer's system.
 */
class OpenOutcomeModelTest {

    private static final String FOLDER = "src/test/java/academy/restassured/lesson01/";
    private static final ExercisePlace PLACE = new ExercisePlace("rest-assured/01-first-request/exercise-1",
            FOLDER + "FirstRequestExerciseTest.java", "FirstRequestExerciseTest.java", 32, OptionalInt.of(25));
    private static final SystemName WINDOWS = new SystemName("Windows 11");
    private static final SystemName MAC = new SystemName("Mac OS X");
    private static final SystemName LINUX = new SystemName("Linux");

    /** A file that opened adds nothing to the page. */
    @Test
    void anOpenedFileAddsNothing() {
        OpenAnswer answer = new OpenAnswer("opened", Optional.empty(), "intellij", Optional.of("OpenedTest.java"),
                Optional.of(7));

        OpenOutcomeModel outcome = OpenOutcomeModelBuilder.build(answer, PLACE, WINDOWS);

        assertThat(outcome.failureShown()).as("an opened file is no failure").isEmpty();
        assertThat(outcome.startingShown()).as("the IDE already runs, so no starting line").isEmpty();
    }

    /** An IDE that is still starting adds one line that names it, or says "your IDE" when the page does not know it. */
    @ParameterizedTest(name = "{0}: {2}")
    @CsvSource({
        "intellij,    open.starting.intellij, Starting IntelliJ IDEA. This can take a few minutes.",
        "vscode,      open.starting.vscode,   Starting Visual Studio Code. This can take a few minutes.",
        "none,        open.starting.unknown,  Starting your IDE. This can take a few minutes.",
        "another-ide, open.starting.unknown,  Starting your IDE. This can take a few minutes."
    })
    void aStartingIdeAddsOneLineThatNamesIt(String ide, String key, String text) {
        OpenAnswer answer = new OpenAnswer("starting", Optional.empty(), ide, Optional.of("OpenedTest.java"),
                Optional.of(7));

        OpenOutcomeModel outcome = OpenOutcomeModelBuilder.build(answer, PLACE, WINDOWS);

        assertThat(outcome.startingShown()).as("the key of the one line for %s", ide).containsExactly(key);
        assertThat(words(key)).as("the line, read from messages.properties").isEqualTo(text);
        assertThat(outcome.failureShown()).as("a starting IDE is no failure").isEmpty();
    }

    /** Each reason the server gives has its own sentence. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"not-a-course", "outside-course", "no-such-file", "not-allowed-type", "line-out-of-range",
        "no-ide-found", "busy", "launch-error", "exit-code"})
    void eachReasonHasItsOwnSentence(String reason) {
        Failure failure = failureOf(refused(Optional.of(reason)), WINDOWS);

        assertThat(failure.words()).as("the key of the sentence for %s", reason).isEqualTo("open.reason." + reason);
        assertThat(words(failure.words())).as("the sentence for %s, read from messages.properties", reason)
                .isNotBlank().endsWith("by hand:");
    }

    /** A reason the page does not know gets the fallback sentence, with the copy line and the keys of any failure. */
    @Test
    void aReasonThePageDoesNotKnowGetsTheFallbackSentence() {
        Failure failure = failureOf(launched("a-reason-added-later", "intellij"), WINDOWS);

        assertThat(words(failure.words())).as("the fallback sentence, never an empty line or a key name")
                .isEqualTo("The file did not open. Open it by hand:");
        assertThat(failure.copyLine()).as("the copy line, as for any failure").contains("LaunchedTest.java:7");
        assertThat(failure.keys()).as("the keys, as for any failure").contains("open.keys.intellij");
    }

    /** A blank reason gets the fallback sentence, with the copy line and the keys of any failure. */
    @Test
    void aBlankReasonGetsTheFallbackSentence() {
        Failure failure = failureOf(launched(" ", "vscode"), WINDOWS);

        assertThat(failure.words()).as("the key of the fallback sentence").isEqualTo("open.reason.unknown");
        assertThat(failure.copyLine()).as("the copy line, as for any failure").contains("LaunchedTest.java:7");
        assertThat(failure.keys()).as("the keys, as for any failure").contains("open.keys.vscode");
    }

    /** A failed answer with no reason at all gets the fallback sentence and the locator's copy line. */
    @Test
    void aMissingReasonGetsTheFallbackSentence() {
        Failure failure = failureOf(refused(Optional.empty()), WINDOWS);

        assertThat(failure.words()).as("the key of the fallback sentence").isEqualTo("open.reason.unknown");
        assertThat(failure.copyLine()).as("the place the locator found").contains("FirstRequestExerciseTest.java:32");
    }

    /** An IDE that did not open the file gives the answer's own file name and line. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"exit-code", "launch-error"})
    void aFailedLaunchGivesTheCopyLineOfTheAnswer(String reason) {
        Failure failure = failureOf(launched(reason, "intellij"), WINDOWS);

        assertThat(failure.copyLine()).as("the file name and line of the answer").contains("LaunchedTest.java:7");
        assertThat(failure.copyLineShown()).as("the copy line, once, for the page to show")
                .containsExactly("LaunchedTest.java:7");
    }

    /** An IDE that did not open the file gives its own Go to File keys, whatever stopped it. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"exit-code", "launch-error"})
    void aFailedLaunchGivesTheKeysOfTheIdeThatWasAsked(String reason) {
        Failure failure = failureOf(launched(reason, "vscode"), WINDOWS);

        assertThat(failure.keysShown()).as("the keys of the answer's IDE after %s", reason)
                .containsExactly("open.keys.vscode");
    }

    /** With no IDE on the computer the copy line stays, and there are no keys to press. */
    @Test
    void noIdeFoundGivesTheCopyLineAndNoKeys() {
        Failure failure = failureOf(launched("no-ide-found", "none"), WINDOWS);

        assertThat(failure.copyLine()).as("the file name and line of the answer").contains("LaunchedTest.java:7");
        assertThat(failure.keysShown()).as("no IDE was chosen, so no keys").isEmpty();
    }

    /** An unknown reason with no IDE chosen gets the fallback sentence and the copy line, and no keys to press. */
    @Test
    void aReasonThePageDoesNotKnowWithNoIdeGetsTheFallbackAndNoKeys() {
        Failure failure = failureOf(launched("a-reason-added-later", "none"), WINDOWS);

        assertThat(failure.words()).as("the key of the fallback sentence").isEqualTo("open.reason.unknown");
        assertThat(failure.copyLine()).as("the file name and line of the answer").contains("LaunchedTest.java:7");
        assertThat(failure.keysShown()).as("no IDE was chosen, so no keys").isEmpty();
    }

    /** With no IDE to start, the sentence gives the way by hand and asks for no second press, which would not help. */
    @Test
    void noIdeFoundGivesTheWayByHandAndNoSecondPress() {
        assertThat(words("open.reason.no-ide-found")).as("the sentence, read from messages.properties")
                .isEqualTo("Kalinka could not start an IDE on this computer. Start yours, then open the file by hand:");
    }

    /** A refused request names no file, so the copy line is the place the locator found; no IDE was chosen. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"not-a-course", "outside-course", "no-such-file", "not-allowed-type", "line-out-of-range",
        "busy"})
    void aRefusedRequestGivesTheLocatorsCopyLineAndNoKeys(String reason) {
        Failure failure = failureOf(refused(Optional.of(reason)), WINDOWS);

        assertThat(failure.copyLine()).as("the place the locator found").contains("FirstRequestExerciseTest.java:32");
        assertThat(failure.keys()).as("no IDE was chosen, so no keys").isEmpty();
    }

    /** The Go to File keys are those of the answer's IDE on the computer's system. */
    @ParameterizedTest(name = "{0} on {1}: {3}")
    @CsvSource({
        "intellij, Windows 11, open.keys.intellij,     IntelliJ IDEA: Ctrl+Shift+N",
        "intellij, Linux,      open.keys.intellij,     IntelliJ IDEA: Ctrl+Shift+N",
        "intellij, Mac OS X,   open.keys.intellij.mac, IntelliJ IDEA: Cmd+Shift+O",
        "vscode,   Windows 11, open.keys.vscode,       Visual Studio Code: Ctrl+P",
        "vscode,   Linux,      open.keys.vscode,       Visual Studio Code: Ctrl+P",
        "vscode,   Mac OS X,   open.keys.vscode.mac,   Visual Studio Code: Cmd+P"
    })
    void theKeysAreThoseOfTheIdeOnTheSystem(String ide, String system, String key, String text) {
        Failure failure = failureOf(launched("exit-code", ide), new SystemName(system));

        assertThat(failure.keysShown()).as("the key of the words for %s on %s", ide, system).containsExactly(key);
        assertThat(words(key)).as("the words, read from messages.properties").isEqualTo(text);
    }

    /** With no single test file found, the page says so, with no copy line and no keys. */
    @Test
    void anExerciseWithNoPlaceSaysSoWithNoCopyLineAndNoKeys() {
        Failure failure = OpenOutcomeModelBuilder.noPlace().failure().orElseThrow();

        assertThat(words(failure.words())).as("the sentence for an exercise with no place")
                .startsWith("Kalinka did not find one test file for this exercise");
        assertThat(failure.copyLineShown()).as("no place, so no copy line").isEmpty();
        assertThat(failure.keysShown()).as("nothing to paste, so no keys").isEmpty();
    }

    /** The help names the keys of both IDEs for the computer's system. */
    @Test
    void theHelpNamesTheKeysOfBothIdes() {
        assertThat(OpenOutcomeModelBuilder.goToFileKeys(WINDOWS)).as("both IDEs on Windows")
                .containsExactly("open.keys.intellij", "open.keys.vscode");
        assertThat(OpenOutcomeModelBuilder.goToFileKeys(MAC)).as("both IDEs on a Mac")
                .containsExactly("open.keys.intellij.mac", "open.keys.vscode.mac");
    }

    /** Only a Mac is a Mac, by the name Java gives the system. */
    @Test
    void onlyAMacIsAMac() {
        assertThat(MAC.isMac()).as("Mac OS X").isTrue();
        assertThat(WINDOWS.isMac()).as("Windows 11").isFalse();
        assertThat(LINUX.isMac()).as("Linux").isFalse();
    }

    /** No failure holds a folder, neither the course's nor the computer's. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"no-such-file", "exit-code", "a-reason-added-later"})
    void noFailureHoldsAFolder(String reason) {
        Failure fromTheAnswer = failureOf(launched(reason, "intellij"), WINDOWS);
        Failure fromTheLocator = failureOf(refused(Optional.of(reason)), WINDOWS);

        assertThat(fromTheAnswer.toString()).as("every field of the failure").doesNotContain("/", "\\");
        assertThat(fromTheLocator.toString()).as("every field of the failure").doesNotContain("/", "\\");
    }

    private static Failure failureOf(OpenAnswer answer, SystemName system) {
        return OpenOutcomeModelBuilder.build(answer, PLACE, system).failure().orElseThrow();
    }

    // An answer given after the file passed every check, so it names the file and the line.
    private static OpenAnswer launched(String reason, String ide) {
        return new OpenAnswer("failed", Optional.of(reason), ide, Optional.of("LaunchedTest.java"), Optional.of(7));
    }

    // An answer given before any IDE was chosen, so it names no file.
    private static OpenAnswer refused(Optional<String> reason) {
        return new OpenAnswer("failed", reason, "none", Optional.empty(), Optional.empty());
    }

    private static String words(String key) {
        return ResourceBundle.getBundle("messages", Locale.ROOT).getString(key);
    }
}
