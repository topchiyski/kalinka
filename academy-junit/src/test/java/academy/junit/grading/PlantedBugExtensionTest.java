package academy.junit.grading;

import academy.core.event.Verdict;
import academy.junit.LaunchOutcome;
import academy.junit.NestedLauncher;
import academy.junit.NestedLauncher.Finished;
import academy.junit.StubServer;
import academy.junit.fixtures.GradedFixtures;
import academy.junit.grading.BugRuns.BugRun;
import academy.junit.grading.GradingRules.Grade;
import academy.junit.grading.GradingRules.Outcome;
import academy.junit.grading.GradingRules.Row;
import academy.junit.spi.CurrentBug;
import academy.junit.spi.ServerUrl;
import academy.junit.spi.BugReportKeys;
import academy.testkit.TestCase;
import io.restassured.RestAssured;
import io.restassured.filter.Filter;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.platform.engine.TestExecutionResult.Status;
import org.junit.platform.engine.UniqueId;
import org.opentest4j.AssertionFailedError;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static academy.junit.grading.FeedbackTest.row;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * PlantedBugExtension end to end: fixture lessons run through a nested Launcher, the real
 * HttpTarget talks to a stub Shelf that lists bugs, counts resets and answers per selector.
 */
class PlantedBugExtensionTest {

    static final String EXERCISE = "rest-assured/01-first-request/exercise-1";
    static final String CAUGHT_BY_200 = "{\"id\":\"bug-answers-200\",\"hidden\":false,\"hint\":\"It said 200 for nothing.\"}";
    static final String CAUGHT_BY_500 = "{\"id\":\"bug-answers-500\",\"hidden\":false,\"hint\":\"It crashed.\"}";
    static final String ESCAPES_AS_404 = "{\"id\":\"bug-answers-404\",\"hidden\":false,\"hint\":\"Look past the status.\"}";

    StubServer stub;
    String previousUrl;
    PrintStream previousOut;

    /** What the IDE saw and what the run printed. */
    record Run(LaunchOutcome ide, String printed) {

        List<String> verdicts() {
            return ide.reportEntries.stream()
                    .map(entry -> entry.get(BugReportKeys.ID) + "=" + entry.get(BugReportKeys.VERDICT))
                    .toList();
        }
    }

    @BeforeEach
    void startTheStub() {
        stub = StubServer.start();
        stub.answer("bug-answers-200", 200);
        stub.answer("bug-answers-500", 500);
        previousUrl = System.getProperty(ServerUrl.PROPERTY);
        System.setProperty(ServerUrl.PROPERTY, stub.url());
        previousOut = System.out;
    }

    @AfterEach
    void stopTheStub() {
        System.setOut(previousOut);
        CurrentBug.clear();
        if (previousUrl == null) {
            System.clearProperty(ServerUrl.PROPERTY);
        } else {
            System.setProperty(ServerUrl.PROPERTY, previousUrl);
        }
        stub.close();
    }

    static String listing(String... bugs) {
        return "[" + String.join(",", bugs) + "]";
    }

    Run run(Class<?>... fixtures) {
        return run(Map.of(), fixtures);
    }

    Run run(Map<String, String> configuration, Class<?>... fixtures) {
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            LaunchOutcome ide = NestedLauncher.run(configuration, List.of(), fixtures);
            return new Run(ide, printed.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(previousOut);
        }
    }

    List<String> runSequence() {
        return stub.requests().stream()
                .filter(request -> request.path().equals(HttpTarget.RESET_PATH)
                        || request.path().equals("/shelf/answer"))
                .map(request -> request.path() + request.bug().map(bug -> " " + bug).orElse(""))
                .toList();
    }

    @Test
    void aSharpTestCatchesEveryBugAndIsGreen() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.Sharp.class);

        assertThat(run.ide().only().status()).isEqualTo(Status.SUCCESSFUL);
        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT", "bug-answers-500=CAUGHT");
        assertThat(run.printed()).contains(row("bug-free Shelf", "PASS"), row("bug-answers-200", "CAUGHT"),
                "Lesson 01, exercise 1: 2 of 2 bugs caught");
    }

    @Test
    void aBugThatEscapesFailsTheTestWithTheCountAndTheHint() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, ESCAPES_AS_404, CAUGHT_BY_500));

        Run run = run(GradedFixtures.Sharp.class);

        Throwable failure = run.ide().only().throwable().orElseThrow();
        assertThat(failure).isInstanceOf(AssertionError.class).isInstanceOf(BugsNotCaught.class);
        assertThat(failure.getMessage()).isEqualTo(String.join(System.lineSeparator(),
                "Lesson 01, exercise 1: 2 of 3 bugs caught",
                row("bug-answers-404", "ESCAPED  Hint: Look past the status.")));
        assertThat(failure.getStackTrace()).as("the message is the whole story").isEmpty();
        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT", "bug-answers-404=ESCAPED",
                "bug-answers-500=CAUGHT");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-07")
    void aTestThatNeverCallsTheShelfLetsEveryBugEscape() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.NeverCallsTheShelf.class);

        assertThat(run.ide().only().status()).isEqualTo(Status.FAILED);
        assertThat(run.verdicts()).containsExactly("bug-answers-200=ESCAPED", "bug-answers-500=ESCAPED");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-08")
    void theStaticSpecAnOwnSpecificationAndAReusedBuilderAllCarryTheSelectorOnlyUnderABug() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.ThreeWaysToSend.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT");
        assertThat(stub.requestsTo("/shelf/answer"))
                .extracting(request -> request.query() + " " + request.bug().orElse("bug-free Shelf"))
                .containsExactly("via=static bug-free Shelf", "via=own bug-free Shelf", "via=reused bug-free Shelf",
                        "via=static bug-answers-200", "via=own bug-answers-200", "via=reused bug-answers-200");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-13")
    void aRepeatedExerciseIsRefusedBeforeItsBodyRunsWithTheLessonContract() {
        GradedFixtures.Repeated.RUNS.set(0);

        Run run = run(GradedFixtures.Repeated.class);

        assertThat(GradedFixtures.Repeated.RUNS).hasValue(0);
        assertThat(run.ide().tests).isNotEmpty().allSatisfy(test -> assertThat(test.throwable().orElseThrow())
                .isInstanceOf(ExtensionConfigurationException.class)
                .hasMessageContaining("lesson contract"));
        assertThat(stub.requestsTo(HttpTarget.BUGS_PATH)).isEmpty();
    }

    @Test
    void aTestTemplateThatIsNotAParameterizedTestIsRefusedAsNotSupportedYet() {
        GradedFixtures.OtherTemplate.RUNS.set(0);

        Run run = run(GradedFixtures.OtherTemplate.class);

        assertThat(GradedFixtures.OtherTemplate.RUNS).hasValue(0);
        assertThat(run.ide().tests).isNotEmpty().allSatisfy(test -> assertThat(test.throwable().orElseThrow())
                .isInstanceOf(ExtensionConfigurationException.class)
                .hasMessage("@GradedAgainstBugs with another test template is not supported yet."
                        + " Use @Test or @ParameterizedTest."));
    }

    static final String HIDDEN_200_WITH_EVERY_FIELD = "{\"id\":\"bug-answers-200\",\"hidden\":true,"
            + "\"description\":\"SECRET DESCRIPTION\",\"category\":\"SECRET CATEGORY\",\"hint\":\"SECRET HINT\"}";

    /** The parameterized test's own node, the one result the IDE shows for the exercise. */
    static Finished template(Run run) {
        assertThat(run.ide().methodContainers).as("containers that come from a method").hasSize(1);
        return run.ide().methodContainers.getFirst();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aSharpParameterizedExerciseCatchesEveryBugAndIsGreen() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.SharpRows.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT", "bug-answers-500=CAUGHT");
        assertThat(template(run).status()).as("the exercise's one result").isEqualTo(Status.SUCCESSFUL);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aParameterizedExercisePrintsItsGradedBlockOnce() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.SharpRows.class);

        assertThat(run.printed().lines().filter(line -> line.contains("bugs caught")))
                .containsExactly("Lesson 01, exercise 1: 2 of 2 bugs caught");
    }

    @Test
    void aParameterizedExerciseReadsItsBugListingOnce() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        run(GradedFixtures.SharpRows.class);

        assertThat(stub.requestsTo(HttpTarget.BUGS_PATH)).as("bug listings read for three rows").hasSize(1);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void oneRowThatFailsByAssertionCatchesTheBug() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.OneRowChecks.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT", "bug-answers-500=CAUGHT");
        assertThat(template(run).status()).isEqualTo(Status.SUCCESSFUL);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aBugThatEveryRowLetsThroughEscapesAndFailsTheExerciseWithTheCount() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, ESCAPES_AS_404));

        Run run = run(GradedFixtures.NoRowChecks.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=ESCAPED", "bug-answers-404=ESCAPED");
        assertThat(template(run).throwable()).get().isInstanceOf(BugsNotCaught.class)
                .extracting(Throwable::getMessage).asString()
                .startsWith("Lesson 01, exercise 1: 0 of 2 bugs caught");
        assertThat(run.ide().tests).extracting(Finished::status).containsOnly(Status.SUCCESSFUL);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aRowThatCrashesNextToARowThatCatchesIsCaughtAndKeepsItsOwnErroredLine() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.OneRowChecksAndOneCrashes.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT");
        assertThat(run.printed().lines().filter(line -> line.contains("bug-answers-200"))).containsExactly(
                row("bug-answers-200", "CAUGHT   status of GET /answer in row 1 ==> expected: <404> but was: <200>"),
                row("bug-answers-200 row 2", "ERRORED  Your test crashed instead of failing an assertion, so this does"
                        + " not count: IllegalStateException: row 2 did not expect this answer"));
    }

    static final String CAUGHT_MESSAGE = "status of GET /answer ==> expected: <404> but was: <200>";

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void aCaughtBugShowsTheAssertionMessageOnItsLine() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, ESCAPES_AS_404));

        Run run = run(GradedFixtures.Sharp.class);

        assertThat(run.printed()).contains(row("bug-answers-200", "CAUGHT   " + CAUGHT_MESSAGE));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void aCaughtBugCarriesTheAssertionMessageInItsEntry() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, ESCAPES_AS_404));

        Run run = run(GradedFixtures.Sharp.class);

        assertThat(run.ide().reportEntries).filteredOn(entry -> entry.get(BugReportKeys.ID).equals("bug-answers-200"))
                .containsExactly(BugReportKeys.entry("bug-answers-200", "CAUGHT", false, null, CAUGHT_MESSAGE));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void anEscapedBugCarriesNoMessage() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, ESCAPES_AS_404));

        Run run = run(GradedFixtures.Sharp.class);

        assertThat(run.ide().reportEntries).filteredOn(entry -> entry.get(BugReportKeys.ID).equals("bug-answers-404"))
                .singleElement().satisfies(entry -> assertThat(entry).doesNotContainKey(BugReportKeys.FAILURE));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void aHiddenBugThatIsCaughtShowsNoMessageInTheBlockOrItsEntry() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_500, "{\"id\":\"bug-answers-200\",\"hidden\":true}"));

        Run run = run(GradedFixtures.Sharp.class);

        assertThat(run.printed().lines().filter(line -> line.contains("bug-answers-200")))
                .containsExactly(row("bug-answers-200", "CAUGHT   (hidden)"));
        assertThat(run.ide().reportEntries).filteredOn(entry -> entry.get(BugReportKeys.ID).equals("bug-answers-200"))
                .containsExactly(BugReportKeys.entry("bug-answers-200", "CAUGHT", true, null, null));
        assertThat(run.printed()).doesNotContain("expected: <404> but was: <200>");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aCrashedRowOfAHiddenBugShowsItsIdTheMarkAndTheCrashOnly() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_500, HIDDEN_200_WITH_EVERY_FIELD));

        Run run = run(GradedFixtures.OneRowChecksAndOneCrashes.class);

        assertThat(run.printed().lines().filter(line -> line.contains("bug-answers-200"))).containsExactly(
                row("bug-answers-200", "CAUGHT   (hidden)"),
                row("bug-answers-200 row 2", "ERRORED  (hidden) Your test crashed instead of failing an assertion,"
                        + " so this does not count: IllegalStateException: row 2 did not expect this answer"));
        assertThat(Stream.of(run.printed(), run.ide().reportEntries.toString()))
                .noneMatch(text -> text.contains("SECRET"));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void rowsThatAllCrashUnderABugAreErrored() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.EveryRowCrashesUnderABug.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=ERRORED");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void everyCrashOfAnErroredBugIsShownOnItsOwnLine() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.EveryRowCrashesUnderABug.class);

        assertThat(run.printed().lines().filter(line -> line.contains("bug-answers-200"))).containsExactly(
                row("bug-answers-200", "ERRORED  Your test crashed instead of failing an assertion, so this does"
                        + " not count: IllegalStateException: row 1 did not expect this answer"),
                row("bug-answers-200 row 2", "ERRORED  Your test crashed instead of failing an assertion, so this does"
                        + " not count: IllegalStateException: row 2 did not expect this answer"));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aRowSourceThatCrashesUnderABugIsErroredAndNeverAnEscape() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.SourceCrashesUnderABug.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=ERRORED");
        assertThat(run.printed()).contains("IllegalStateException: the row source crashed under a bug");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aParameterizedTestDeclaredThroughAnAnnotationOfTheLessonsOwnIsGraded() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.OwnParameterizedAnnotation.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aResetPrecedesEveryRowOnTheCorrectBuildAndUnderEveryBugAndOneFollowsTheExercise() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        run(GradedFixtures.SharpRows.class);

        assertThat(runSequence()).containsExactlyElementsOf(Stream.of(threeRowsUnder(""),
                        threeRowsUnder(" bug-answers-200"), threeRowsUnder(" bug-answers-500"), List.of("/shelf/reset"))
                .flatMap(List::stream).toList());
    }

    static List<String> threeRowsUnder(String selector) {
        String answer = "/shelf/answer" + selector;
        return List.of("/shelf/reset", answer, "/shelf/reset", answer, "/shelf/reset", answer);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void aRowThatFailsOnTheCorrectBuildShowsItsOwnFailureMessage() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.OneRowFailsOnTheCorrectBuild.class);

        assertThat(run.ide().tests.get(1).throwable().orElseThrow()).isInstanceOf(AssertionFailedError.class)
                .hasMessage("status of GET /answer in row 2 ==> expected: <200> but was: <404>");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void aRowThatFailsOnTheCorrectBuildShowsTheStackTraceOfTheLearnersOwnAssertion() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.OneRowFailsOnTheCorrectBuild.class);

        assertThat(run.ide().tests.get(1).throwable().orElseThrow().getStackTrace())
                .anySatisfy(frame -> assertThat(frame.getMethodName()).isEqualTo("rows"));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void theOtherRowsStillRunOnTheCorrectBuildWhenOneFails() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.OneRowFailsOnTheCorrectBuild.class);

        assertThat(run.ide().tests).extracting(Finished::status)
                .containsExactly(Status.SUCCESSFUL, Status.FAILED, Status.SUCCESSFUL);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void aRowThatFailsOnTheCorrectBuildRunsNoBug() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        run(GradedFixtures.OneRowFailsOnTheCorrectBuild.class);

        assertThat(stub.requests()).as("requests that select a bug")
                .allSatisfy(request -> assertThat(request.bug()).isEmpty());
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void aRowThatFailsOnTheCorrectBuildRecordsNoVerdict() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.OneRowFailsOnTheCorrectBuild.class);

        assertThat(run.ide().reportEntries).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void aRowThatFailsOnTheCorrectBuildPrintsThatTheExerciseIsNotGraded() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.OneRowFailsOnTheCorrectBuild.class);

        assertThat(run.printed()).contains("Lesson 01, exercise 1: not graded."
                + " Make your test pass against the bug-free Shelf first");
    }

    @Test
    void anExerciseThatIsNotGradedIsResetBeforeEachRowAndOnceAfterItsLastRow() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        run(GradedFixtures.OneRowFailsOnTheCorrectBuild.class);

        assertThat(stub.requestsTo(HttpTarget.RESET_PATH)).as("resets for three rows").hasSize(4);
    }

    @Test
    void anExerciseWhoseLookupCrashesKeepsThatCrashAsTheFailureOfEveryRow() {
        System.setProperty(ServerUrl.PROPERTY, "http://example.com:8080");

        Run run = run(GradedFixtures.GradedBeforeItsLesson.class);

        assertThat(run.ide().tests).hasSize(2).allSatisfy(row -> assertThat(row.throwable().orElseThrow())
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("the host must be localhost"));
    }

    @Test
    void anExerciseWhoseLookupCrashesDoesNotFailAgainAfterItsLastRow() {
        System.setProperty(ServerUrl.PROPERTY, "http://example.com:8080");

        Run run = run(GradedFixtures.GradedBeforeItsLesson.class);

        assertThat(template(run).throwable()).as("what the exercise's own result failed with after its last row")
                .isEmpty();
    }

    @Test
    void anExerciseWhoseLookupCrashesPrintsNoGrading() {
        System.setProperty(ServerUrl.PROPERTY, "http://example.com:8080");

        Run run = run(GradedFixtures.GradedBeforeItsLesson.class);

        assertThat(run.printed()).doesNotContain("not graded").doesNotContain("bugs caught");
    }

    @Test
    void aFailedResetOnTheCorrectBuildFailsEveryRowWithWhatToDoAndIsNeverNotGraded() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));
        stub.failEveryReset();

        Run run = run(GradedFixtures.SharpRows.class);

        assertThat(run.ide().tests).isNotEmpty().allSatisfy(test -> assertThat(test.throwable().orElseThrow())
                .isInstanceOf(ShelfTrouble.class).hasMessageContaining("could not reset its data (it answered 500)"));
        assertThat(run.ide().reportEntries).as("trouble is never a verdict").isEmpty();
        assertThat(run.printed()).doesNotContain("not graded");
    }

    @Test
    void aFailedResetOnTheCorrectBuildDoesNotFailTheExerciseAgainAfterItsLastRow() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));
        stub.failEveryReset();

        Run run = run(GradedFixtures.SharpRows.class);

        assertThat(template(run).throwable()).as("what the exercise's own result failed with after its last row")
                .isEmpty();
    }

    @Test
    void aFailedResetInsideTheBugRunOfARowFailsTheExerciseWithWhatToDoAndRecordsNothing() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));
        stub.failReset(4);

        Run run = run(GradedFixtures.SharpRows.class);

        // JUnit wraps an exception thrown while it closes the template's store; the trouble is the cause.
        assertThat(template(run).throwable().orElseThrow()).cause().isInstanceOf(ShelfTrouble.class)
                .hasMessageContaining("could not reset its data (it answered 503)").hasMessageContaining("./academy");
        assertThat(run.ide().reportEntries).as("trouble is never a verdict").isEmpty();
        assertThat(run.printed()).doesNotContain("not graded");
        assertThat(CurrentBug.get()).isEmpty();
    }

    @Test
    void aTestFactoryExerciseIsRefusedAsNotSupportedYet() {
        GradedFixtures.Factory.RUNS.set(0);

        Run run = run(GradedFixtures.Factory.class);

        assertThat(GradedFixtures.Factory.RUNS).hasValue(0);
        assertThat(run.ide().methodContainers).singleElement()
                .satisfies(factory -> assertThat(factory.throwable().orElseThrow()).hasMessageContaining("not supported yet"));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void aFailingCorrectBuildShowsTheLearnersOwnFailureMessageAndStackTrace() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.FailsOnTheCorrectBuild.class);

        Throwable failure = run.ide().only().throwable().orElseThrow();
        assertThat(failure).isInstanceOf(AssertionFailedError.class)
                .hasMessage("status of GET /answer ==> expected: <200> but was: <404>");
        assertThat(failure.getStackTrace()).as("the stack trace of the learner's own assertion")
                .anySatisfy(frame -> assertThat(frame.getMethodName()).isEqualTo("expectsTheWrongStatus"));
        assertThat(run.printed()).contains("Lesson 01, exercise 1: not graded."
                + " Make your test pass against the bug-free Shelf first");
    }

    @Test
    void aFailingCorrectBuildRunsNoBugAndKeepsTheLearnersOwnFailure() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.FailsOnTheCorrectBuild.class);

        assertThat(run.ide().only().throwable().orElseThrow()).isInstanceOf(AssertionFailedError.class)
                .hasMessageContaining("status of GET /answer");
        assertThat(stub.requests()).as("no request selects a bug")
                .allSatisfy(request -> assertThat(request.bug()).isEmpty());
        assertThat(run.ide().reportEntries).isEmpty();
        assertThat(run.printed()).contains("Lesson 01, exercise 1: not graded."
                + " Make your test pass against the bug-free Shelf first");
        assertThat(stub.requestsTo(HttpTarget.RESET_PATH)).as("a reset before the run and one after it").hasSize(2);
    }

    @Test
    void aCrashUnderABugIsErrored() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.CrashesUnderABug.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=ERRORED");
    }

    @Test
    void aCrashUnderABugIsShownWithItsExceptionAndThatItDoesNotCount() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.CrashesUnderABug.class);

        assertThat(run.printed()).contains(row("bug-answers-200", "ERRORED  Your test crashed instead of failing an"
                + " assertion, so this does not count: IllegalStateException: did not expect this answer"));
    }

    @Test
    void anAssumptionFailureUnderABugIsErrored() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.AssumesUnderABug.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=ERRORED");
    }

    @Test
    void aTestThatDoesNotRunUnderABugIsErrored() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.SetupFailsUnderABug.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=ERRORED");
    }

    @Test
    void aTestThatDoesNotRunUnderABugIsShownWithTheFailureThatStoppedIt() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.SetupFailsUnderABug.class);

        assertThat(run.printed()).contains("IllegalStateException: setup failed under a bug");
    }

    static final PlantedBug ANSWERS_200 = new PlantedBug("bug-answers-200", false, Optional.empty());
    static final UniqueId HANGS = UniqueId.forEngine("junit-jupiter")
            .append("class", GradedFixtures.HangsUnderABug.class.getName())
            .append("method", "waitsForever(io.restassured.specification.RequestSpecification)");

    BugRun runTheHangingTestWithAShortLimit() {
        List<BugRun> runs = runUnderTheBug(HANGS, Duration.ofMillis(300));
        assertThat(runs).as("the runs of a plain test").hasSize(1);
        return runs.getFirst();
    }

    List<BugRun> runUnderTheBug(UniqueId test, Duration timeLimit) {
        return new BugRuns(new HttpTarget(ServerUrl.parse(stub.url())), timeLimit).run(test, ANSWERS_200);
    }

    static UniqueId templateOf(Class<?> fixture, String method) {
        return UniqueId.forEngine("junit-jupiter").append("class", fixture.getName()).append("test-template", method);
    }

    static final UniqueId SLOW_ROWS = templateOf(GradedFixtures.SlowRows.class, "rows(int)");
    static final UniqueId CHECKS_AND_HANGS = templateOf(GradedFixtures.OneRowChecksAndOneHangs.class,
            "rows(int, io.restassured.specification.RequestSpecification)");

    @Test
    @TestCase("TEST-CONDITION-GRADER-05")
    void rowsThatEachFitTheTimeLimitPassEvenWhenTogetherTheyOutliveIt() {
        List<BugRun> rows = runUnderTheBug(SLOW_ROWS, Duration.ofMillis(500));

        assertThat(rows).extracting(BugRun::outcome).as("three rows of 250 ms each under a limit of 500 ms")
                .containsExactly(Outcome.PASSED, Outcome.PASSED, Outcome.PASSED);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-05")
    void aRowThatHangsTimesOutAloneAndTheRowBeforeItKeepsItsOwnOutcome() {
        long started = System.nanoTime();

        List<BugRun> rows = runUnderTheBug(CHECKS_AND_HANGS, Duration.ofMillis(300));

        assertThat(rows).extracting(BugRun::outcome).containsExactly(Outcome.ASSERTION_FAILED, Outcome.TIMED_OUT);
        assertThat(Duration.ofNanos(System.nanoTime() - started)).as("time until the limit stopped the hanging row")
                .isLessThan(Duration.ofSeconds(10));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aCatchNextToARowThatTimedOutIsCaughtAndKeepsTheTimeoutOnARowLine() {
        List<BugRun> rows = runUnderTheBug(CHECKS_AND_HANGS, Duration.ofMillis(300));

        Grade grade = GradingRules.grade(ANSWERS_200, Outcome.PASSED, rows);

        assertThat(grade.verdict()).isEqualTo(Verdict.CAUGHT);
        assertThat(grade.crashedRows()).as("the rows with a line of their own").extracting(Row::number)
                .containsExactly(2);
    }

    @Test
    void aBugRunThatOutlivesItsTimeLimitEndsAsATimeoutAndIsErrored() {
        long started = System.nanoTime();

        BugRun run = runTheHangingTestWithAShortLimit();

        assertThat(Duration.ofNanos(System.nanoTime() - started)).as("time until the limit stopped the run")
                .isLessThan(Duration.ofSeconds(10));
        assertThat(run.failure()).containsInstanceOf(TimeoutException.class);
        assertThat(GradingRules.grade(ANSWERS_200, Outcome.PASSED, run.outcome(), run.failure()).verdict())
                .isEqualTo(Verdict.ERRORED);
    }

    @Test
    void theSelectionIsClearedAfterABugRunThatTimedOut() {
        runTheHangingTestWithAShortLimit();

        assertThat(CurrentBug.get()).as("the bug selected after the run").isEmpty();
    }

    @Test
    void aRequestFromAnotherThreadCarriesTheSelectorOnlyDuringABugRun() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.SendsFromAnotherThread.class);
        run(GradedFixtures.NotGraded.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT");
        assertThat(stub.requestsTo("/shelf/answer")).extracting(request -> request.bug().orElse("none"))
                .containsExactly("none", "none", "bug-answers-200", "bug-answers-200", "none");
        assertThat(CurrentBug.get()).isEmpty();
    }

    @Test
    void aResetPrecedesEveryRunAndOneFollowsTheExercise() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        run(GradedFixtures.Sharp.class);

        assertThat(runSequence()).containsExactly("/shelf/reset", "/shelf/answer",
                "/shelf/reset", "/shelf/answer bug-answers-200",
                "/shelf/reset", "/shelf/answer bug-answers-500",
                "/shelf/reset");
    }

    @Test
    void aBeforeEachThatCreatesDataRunsAgainAfterTheResetOfEveryBugRun() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, CAUGHT_BY_500));
        GradedFixtures.CreatesDataFirst.CREATED.set(0);

        Run run = run(GradedFixtures.CreatesDataFirst.class);

        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT", "bug-answers-500=CAUGHT");
        assertThat(GradedFixtures.CreatesDataFirst.CREATED).hasValue(3);
        assertThat(stub.requests()).extracting(StubServer.Request::path)
                .filteredOn(path -> List.of("/shelf/reset", "/shelf/books").contains(path))
                .containsExactly("/shelf/reset", "/shelf/books", "/shelf/reset", "/shelf/books",
                        "/shelf/reset", "/shelf/books", "/shelf/reset");
    }

    @Test
    void aHiddenBugShowsItsIdOnlyEverywhere() {
        String hiddenWithAHint = "{\"id\":\"bug-hidden-escape\",\"hidden\":true,\"hint\":\"SECRET HINT\"}";
        String hiddenCaught = "{\"id\":\"bug-answers-500\",\"hidden\":true}";
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, hiddenWithAHint, hiddenCaught));

        Run run = run(GradedFixtures.Sharp.class);

        String failure = run.ide().only().throwable().orElseThrow().getMessage();
        assertThat(run.printed()).contains(row("bug-hidden-escape", "ESCAPED  (hidden)"),
                row("bug-answers-500", "CAUGHT   (hidden)"));
        assertThat(Stream.of(run.printed(), failure, run.ide().reportEntries.toString()))
                .noneMatch(text -> text.contains("SECRET"));
        assertThat(run.ide().reportEntries).filteredOn(entry -> entry.get(BugReportKeys.HIDDEN).equals("true"))
                .allSatisfy(entry -> assertThat(entry).doesNotContainKey(BugReportKeys.HINT));
    }

    static final String HIDDEN_WITH_EVERY_FIELD = "{\"id\":\"bug-answers-404\",\"hidden\":true,"
            + "\"description\":\"SECRET DESCRIPTION\",\"category\":\"SECRET CATEGORY\",\"hint\":\"SECRET HINT\"}";

    @Test
    @TestCase("TEST-CONDITION-GRADER-19")
    void aHiddenBugIsShownByItsIdOnlyEvenWhenTheListingDescribesIt() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, HIDDEN_WITH_EVERY_FIELD));

        Run run = run(GradedFixtures.Sharp.class);

        String hiddenRow = row("bug-answers-404", "ESCAPED  (hidden)");
        String failure = run.ide().only().throwable().orElseThrow().getMessage();
        assertThat(run.printed().lines().filter(line -> line.contains("bug-answers-404"))).containsExactly(hiddenRow);
        assertThat(failure.lines().filter(line -> line.contains("bug-answers-404"))).containsExactly(hiddenRow);
        assertThat(run.ide().reportEntries).filteredOn(entry -> entry.get(BugReportKeys.ID).equals("bug-answers-404"))
                .containsExactly(BugReportKeys.entry("bug-answers-404", "ESCAPED", true, null, null));
        assertThat(Stream.of(run.printed(), failure, run.ide().reportEntries.toString()))
                .noneMatch(text -> text.contains("SECRET"));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-18")
    void anItemWhoseBugsAreAllHiddenFailsWithTheCountOnlyWhenOneEscapes() {
        stub.listing(EXERCISE, listing("{\"id\":\"bug-answers-200\",\"hidden\":true}",
                "{\"id\":\"bug-answers-404\",\"hidden\":true}"));

        Run run = run(GradedFixtures.Sharp.class);

        assertThat(run.ide().only().throwable().orElseThrow()).isInstanceOf(BugsNotCaught.class)
                .hasMessage("Lesson 01, exercise 1: 1 of 2 bugs caught");
        assertThat(run.printed().strip()).isEqualTo("Lesson 01, exercise 1: 1 of 2 bugs caught");
        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT", "bug-answers-404=ESCAPED");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-18")
    void anItemWhoseBugsAreAllHiddenPrintsTheCountOnly() {
        stub.listing(EXERCISE, listing("{\"id\":\"bug-answers-200\",\"hidden\":true}",
                "{\"id\":\"bug-answers-500\",\"hidden\":true}"));

        Run run = run(GradedFixtures.Sharp.class);

        assertThat(run.printed().strip()).isEqualTo("Lesson 01, exercise 1: 2 of 2 bugs caught");
        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT", "bug-answers-500=CAUGHT");
    }

    @Test
    void noServerFailsTheTestWithWhatToDoAndRecordsNothing() {
        System.setProperty(ServerUrl.PROPERTY, "http://127.0.0.1:" + StubServer.closedPort());

        Run run = run(GradedFixtures.Sharp.class);

        assertTrouble(run, "could not reach its server");
    }

    @Test
    void anAnswerThatIsNotKalinkasFailsTheTestWithWhatToDo() {
        stub.listingAnswers(new StubServer.Answer(404, "text/html", "<html>not found</html>"));

        Run run = run(GradedFixtures.Sharp.class);

        assertTrouble(run, "not the Kalinka server");
    }

    @Test
    void aListingThatIsNotAnArrayFailsTheTestWithWhatToDo() {
        stub.listingAnswers(new StubServer.Answer(200, "application/json", "{\"bugs\":[]}"));

        Run run = run(GradedFixtures.Sharp.class);

        assertTrouble(run, "not a JSON array");
    }

    @Test
    void aListingThatCannotBeParsedFailsTheTestWithWhatToDo() {
        stub.listingAnswers(new StubServer.Answer(200, "application/json", "[{\"id\":"));

        Run run = run(GradedFixtures.Sharp.class);

        assertTrouble(run, "the bug listing is not JSON");
    }

    @Test
    void aListedBugWithoutAnIdFailsTheTestWithWhatToDo() {
        stub.listing(EXERCISE, listing("{\"hidden\":false}"));

        Run run = run(GradedFixtures.Sharp.class);

        assertTrouble(run, "has no id or hidden");
    }

    @Test
    void anItemWithoutPlantedBugsFailsTheTestWithWhatToDo() {
        Run run = run(GradedFixtures.Sharp.class);

        assertTrouble(run, "no planted bugs for rest-assured/01-first-request/exercise-1");
    }

    @Test
    void aFailedResetFailsTheTestWithWhatToDo() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));
        stub.failEveryReset();

        Run run = run(GradedFixtures.Sharp.class);

        assertTrouble(run, "could not reset its data (it answered 500)");
    }

    @Test
    void aFailedResetInsideABugRunFailsTheTestWithWhatToDoAndRecordsNothing() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));
        stub.failReset(2);

        Run run = run(GradedFixtures.Sharp.class);

        assertTrouble(run, "could not reset its data (it answered 503)");
        assertThat(CurrentBug.get()).isEmpty();
    }

    @Test
    void aListingThatIsNotJsonFailsTheTestWithWhatToDo() {
        stub.listingAnswers(new StubServer.Answer(200, "text/html", "[]"));

        Run run = run(GradedFixtures.Sharp.class);

        assertTrouble(run, "GET /shelf/bugs answered 200");
    }

    void assertTrouble(Run run, String expected) {
        Throwable failure = run.ide().only().throwable().orElseThrow();
        assertThat(failure).isInstanceOf(ShelfTrouble.class).hasMessageContaining(expected);
        assertThat(failure.getMessage()).contains("./academy");
        assertThat(run.ide().reportEntries).as("trouble is never a verdict").isEmpty();
        assertThat(run.printed()).doesNotContain("not graded");
    }

    @Test
    void ofBorrowsTheBugsOfAnotherItem() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200));

        Run run = run(GradedFixtures.Borrows.class);

        assertThat(stub.requestsTo(HttpTarget.BUGS_PATH)).extracting(StubServer.Request::query)
                .containsExactly("item=rest-assured/01-first-request/exercise-1");
        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-17")
    void aDiagnosisIsGradedByTheExercisesBugs() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, ESCAPES_AS_404));

        Run run = run(GradedFixtures.Diagnosis.class);

        assertThat(stub.requestsTo(HttpTarget.BUGS_PATH)).extracting(StubServer.Request::query)
                .containsExactly("item=rest-assured/01-first-request/exercise-1");
        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT", "bug-answers-404=ESCAPED");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-17")
    void aDiagnosisIsShownUnderItsOwnItem() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, ESCAPES_AS_404));

        Run run = run(GradedFixtures.Diagnosis.class);

        assertThat(run.printed()).contains("Lesson 01, red test 1: 1 of 2 bugs caught")
                .doesNotContain("Lesson 01, exercise 1");
        assertThat(run.ide().only().throwable().orElseThrow().getMessage())
                .startsWith("Lesson 01, red test 1: 1 of 2 bugs caught")
                .doesNotContain("Lesson 01, exercise 1");
    }

    static final String BAD_EXAMPLE = "rest-assured/01-first-request/bad-and-good-example-1";

    @Test
    void theBadExampleOfAPairStaysRedWhenItLetsABugThrough() {
        stub.listing(BAD_EXAMPLE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.BadExampleFixture.class);

        assertThat(run.ide().only().status()).as("the bad example's escapes are the lesson").isEqualTo(Status.FAILED);
        assertThat(run.verdicts()).containsExactly("bug-answers-200=CAUGHT", "bug-answers-500=ESCAPED");
    }

    @Test
    void theBadExamplesPrintedResultAndFailureStartWithItsLabel() {
        stub.listing(BAD_EXAMPLE, listing(CAUGHT_BY_200, CAUGHT_BY_500));

        Run run = run(GradedFixtures.BadExampleFixture.class);

        String label = "this is the bad example";
        assertThat(run.printed()).startsWith(label)
                .contains("Lesson 01, bad and good example 1: 1 of 2 bugs caught",
                row("bug-answers-500", "ESCAPED  Hint: It crashed."));
        assertThat(run.ide().only().throwable().orElseThrow().getMessage()).startsWith(label)
                .contains("Lesson 01, bad and good example 1: 1 of 2 bugs caught",
                        row("bug-answers-500", "ESCAPED  Hint: It crashed."));
    }

    @Test
    void gradedAgainstBugsWithoutLessonIsRefusedBeforeItsBodyRuns() {
        GradedFixtures.GradedWithoutLesson.bodyRan = false;

        Run run = run(GradedFixtures.GradedWithoutLesson.class);

        assertThat(run.ide().only().throwable().orElseThrow())
                .hasMessageContaining("@GradedAgainstBugs needs @Lesson");
        assertThat(GradedFixtures.GradedWithoutLesson.bodyRan).as("the test body ran").isFalse();
    }

    @Test
    void aLessonTestThatIsNotGradedRunsOnceWithoutAResetOrABugRun() {
        GradedFixtures.NotGraded.RUNS.set(0);

        Run run = run(GradedFixtures.NotGraded.class);

        assertThat(run.ide().only().status()).isEqualTo(Status.SUCCESSFUL);
        assertThat(GradedFixtures.NotGraded.RUNS).hasValue(1);
        assertThat(stub.requests()).extracting(StubServer.Request::path)
                .doesNotContain(HttpTarget.RESET_PATH, HttpTarget.BUGS_PATH);
    }

    @Test
    void theStaticSpecAndFiltersAreRestoredAfterATestThatThrows() {
        RequestSpecification before = RestAssured.given();
        RestAssured.requestSpecification = before;
        List<Filter> filtersBefore = List.copyOf(RestAssured.filters());
        try {
            Run run = run(GradedFixtures.Throws.class);

            assertThat(run.ide().only().throwable().orElseThrow()).hasMessage("thrown on purpose");
            assertThat(RestAssured.requestSpecification).isSameAs(before);
            assertThat(RestAssured.filters()).isEqualTo(filtersBefore);
        } finally {
            RestAssured.requestSpecification = null;
        }
    }

    @Test
    void parallelModeGivesTheSameVerdictsAsASequentialRun() {
        stub.listing(EXERCISE, listing(CAUGHT_BY_200, ESCAPES_AS_404));
        stub.listing("rest-assured/02-response-bodies/exercise-1", listing(CAUGHT_BY_500, ESCAPES_AS_404));
        Map<String, String> parallel = Map.of("junit.jupiter.execution.parallel.enabled", "true",
                "junit.jupiter.execution.parallel.mode.default", "concurrent",
                "junit.jupiter.execution.parallel.mode.classes.default", "concurrent");

        Run sequential = run(GradedFixtures.Sharp.class, GradedFixtures.SharpToo.class);
        Run concurrent = run(parallel, GradedFixtures.Sharp.class, GradedFixtures.SharpToo.class);

        assertThat(sorted(concurrent.verdicts())).isEqualTo(sorted(sequential.verdicts()))
                .containsExactly("bug-answers-200=CAUGHT", "bug-answers-404=ESCAPED", "bug-answers-404=ESCAPED",
                        "bug-answers-500=CAUGHT");
    }

    static List<String> sorted(List<String> verdicts) {
        return verdicts.stream().sorted(Comparator.naturalOrder()).collect(Collectors.toList());
    }
}
