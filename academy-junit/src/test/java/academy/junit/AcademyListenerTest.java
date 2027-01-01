package academy.junit;

import academy.core.event.ErrorInfo;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.core.log.EventLog;
import academy.core.redact.Redactor;
import academy.junit.fixtures.FixtureLessons;
import academy.junit.fixtures.GradedFixtures;
import academy.junit.spi.ServerUrl;
import academy.junit.spi.BugReportKeys;
import academy.testkit.TestCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.launcher.TestExecutionListener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * AcademyListener (grading-engine.md "Event emission"). Fixture lessons run through
 * a nested Launcher with auto-registration off; the listener gets a temporary home and a stub
 * or real notifier. Every event read here passed SchemaAssert first ({@link WrittenEvents}).
 */
class AcademyListenerTest {

    @TempDir
    Path home;

    final List<String> warnings = new CopyOnWriteArrayList<>();
    final RecordingNotifier notifier = new RecordingNotifier();
    String previousUrl;

    /** The fixture lessons call no server, so the engine never looks for one on the default address. */
    @BeforeEach
    void pointTheEngineAtNoServer() {
        previousUrl = System.getProperty(ServerUrl.PROPERTY);
        System.setProperty(ServerUrl.PROPERTY, "http://127.0.0.1:" + StubServer.closedPort());
    }

    @AfterEach
    void restoreTheServerUrl() {
        restore(previousUrl);
    }

    /** Remembers the event IDs it was asked to send. */
    private static final class RecordingNotifier implements Notifier {
        final List<String> ids = new CopyOnWriteArrayList<>();

        @Override
        public void notify(String eventId) {
            ids.add(eventId);
        }

        @Override
        public void awaitInFlight(Duration max) {
        }
    }

    // Throws on every notification, as a notifier with a bug would.
    private static final class BrokenNotifier implements Notifier {

        @Override
        public void notify(String eventId) {
            throw new IllegalStateException("notifier broke");
        }

        @Override
        public void awaitInFlight(Duration max) {
        }
    }

    AcademyListener listener() {
        return listener(notifier);
    }

    AcademyListener listener(Notifier notifier) {
        return listener(home, notifier);
    }

    AcademyListener listener(Path homeFolder, Notifier notifier) {
        EventLog log = new EventLog(homeFolder, EventLog.DEFAULT_LOCK_BUDGET, warnings::add, Redactor.forCurrentUser());
        return new AcademyListener(log, notifier, Clock.systemUTC(), warnings::add);
    }

    static List<Object> asReported(Map<String, String> entry) {
        return List.of(entry.get(BugReportKeys.ID), entry.get(BugReportKeys.VERDICT),
                Boolean.parseBoolean(entry.get(BugReportKeys.HIDDEN)),
                String.valueOf(entry.get(BugReportKeys.HINT)));
    }

    static List<Object> asRecorded(BugResult bug) {
        return List.of(bug.id(), bug.verdict().name(), bug.hidden(), String.valueOf(bug.hint()));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-11")
    void oneExerciseRunWithThreeBugsWritesExactlyOneEventWithTheVerdictsTheIdeReported() {
        LaunchOutcome ide = NestedLauncher.run(listener(), FixtureLessons.ThreeBugs.class);

        assertThat(ide.only().status()).isEqualTo(TestExecutionResult.Status.SUCCESSFUL);
        List<TestFinished> events = WrittenEvents.testFinished(home);
        assertThat(events).hasSize(1);
        TestFinished event = events.getFirst();
        assertThat(event.item()).isEqualTo("rest-assured/03-collections-and-pagination/exercise-1");
        assertThat(event.status()).isEqualTo("PASSED");
        assertThat(event.bugs()).extracting(BugResult::id)
                .containsExactly("bug-pagination-off-by-one", "bug-404-returns-200", "bug-title-null");
        assertThat(event.bugs().stream().map(AcademyListenerTest::asRecorded).toList())
                .isEqualTo(ide.reportEntries.stream().map(AcademyListenerTest::asReported).toList());
        assertThat(ide.reportEntries).hasSize(3);
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-12")
    void anExampleTestAndATheoryCheckEachWriteOneEventWithNoBugsAndStatusOnly() {
        LaunchOutcome ide = NestedLauncher.run(listener(), FixtureLessons.ExampleAndTheory.class);

        assertThat(ide.tests).extracting(NestedLauncher.Finished::status)
                .containsOnly(TestExecutionResult.Status.SUCCESSFUL);
        List<TestFinished> events = WrittenEvents.testFinished(home);
        assertThat(events).extracting(TestFinished::item, TestFinished::status, TestFinished::bugs, TestFinished::error)
                .containsExactlyInAnyOrder(
                        tuple("rest-assured/02-response-bodies/example-1", "PASSED", List.of(), null),
                        tuple("rest-assured/02-response-bodies/theory-1", "PASSED", List.of(), null));
        assertThat(warnings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-14")
    void twoVisibleAndOneHiddenBugAreAllRecordedAndTheHiddenOneCarriesNoHint() {
        NestedLauncher.run(listener(), FixtureLessons.Hidden.class);

        List<TestFinished> events = WrittenEvents.testFinished(home);
        assertThat(events).hasSize(1);
        assertThat(events.getFirst().bugs()).containsExactly(
                new BugResult("bug-created-returns-200", Verdict.CAUGHT, false, "Check the status of a create", null),
                new BugResult("bug-location-missing", Verdict.ESCAPED, false, "Check the Location header", null),
                new BugResult("bug-hidden-price", Verdict.CAUGHT, true, null, null));
        String line = WrittenEvents.lines(home).getFirst();
        assertThat(line).contains("\"id\":\"bug-hidden-price\",\"verdict\":\"CAUGHT\",\"hidden\":true}")
                .doesNotContain("SECRET HIDDEN HINT");
    }

    @Test
    void aTestWithoutLessonWritesNothing() {
        LaunchOutcome ide = NestedLauncher.run(listener(), FixtureLessons.NotALesson.class);

        assertThat(ide.only().status()).isEqualTo(TestExecutionResult.Status.SUCCESSFUL);
        assertThat(WrittenEvents.lines(home)).isEmpty();
        assertThat(notifier.ids).isEmpty();
        assertThat(warnings).isEmpty();
    }

    @Test
    void aSkippedLessonWritesNothing() {
        LaunchOutcome ide = NestedLauncher.run(listener(), FixtureLessons.Skipped.class);

        assertThat(ide.skipped).hasSize(1);
        assertThat(WrittenEvents.lines(home)).isEmpty();
        assertThat(warnings).isEmpty();
    }

    @Test
    void aParameterizedLessonWithOneFailingRowWritesOneFailedEvent() {
        LaunchOutcome ide = NestedLauncher.run(listener(), FixtureLessons.ParameterizedOneFailingRow.class);

        assertThat(ide.tests).extracting(NestedLauncher.Finished::status).containsExactly(
                TestExecutionResult.Status.SUCCESSFUL, TestExecutionResult.Status.FAILED,
                TestExecutionResult.Status.SUCCESSFUL);
        List<TestFinished> events = WrittenEvents.testFinished(home);
        assertThat(events).hasSize(1);
        TestFinished event = events.getFirst();
        assertThat(event.item()).isEqualTo("rest-assured/03-collections-and-pagination/exercise-2");
        assertThat(event.status()).isEqualTo("FAILED");
        assertThat(event.error()).isEqualTo(new ErrorInfo("AssertionFailedError: row 2 ==> expected: <0> but was: <1>"));
        assertThat(event.bugs()).isEmpty();
        assertThat(notifier.ids).containsExactly(event.id());
    }

    @Test
    void aGradedRunWhereABugEscapedIsRecordedAsFailedWithItsVerdicts() {
        LaunchOutcome ide = NestedLauncher.run(listener(), FixtureLessons.GradedOneEscaped.class);

        assertThat(ide.only().status()).isEqualTo(TestExecutionResult.Status.FAILED);
        assertThat(WrittenEvents.testFinished(home))
                .extracting(TestFinished::item, TestFinished::status, TestFinished::error)
                .as("the event's status is the result the IDE shows")
                .containsExactly(tuple("rest-assured/03-collections-and-pagination/exercise-4", "FAILED",
                        new ErrorInfo("AssertionError: Lesson 03, exercise 4: 1 of 2 bugs caught")));
        assertThat(WrittenEvents.testFinished(home).getFirst().bugs())
                .extracting(BugResult::id, BugResult::verdict)
                .containsExactly(tuple("bug-caught", Verdict.CAUGHT), tuple("bug-escaped", Verdict.ESCAPED));
    }

    @Test
    void aFailedLessonWithoutVerdictsKeepsItsFailedStatus() {
        NestedLauncher.run(listener(), FixtureLessons.FailingAndAborted.class);

        assertThat(WrittenEvents.testFinished(home))
                .filteredOn(event -> event.item().equals("rest-assured/01-first-request/exercise-1"))
                .extracting(TestFinished::status).containsExactly("FAILED");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-11")
    void theRealEngineWritesOneEventPerExerciseWhoseVerdictsAreThePrintedOnes() {
        try (StubServer stub = StubServer.start()) {
            stub.listing("rest-assured/01-first-request/exercise-1",
                    "[{\"id\":\"bug-answers-200\",\"hidden\":false,\"hint\":\"It said 200.\"},"
                    + "{\"id\":\"bug-answers-404\",\"hidden\":false,\"hint\":\"Look past the status.\"},"
                    + "{\"id\":\"bug-answers-500\",\"hidden\":true}]");
            stub.answer("bug-answers-200", 200);
            stub.answer("bug-answers-500", 500);

            String printed = gradeWithTheRealEngine(stub, GradedFixtures.Sharp.class);

            List<TestFinished> events = WrittenEvents.testFinished(home);
            assertThat(events).hasSize(1);
            assertThat(events.getFirst().status()).as("bug-answers-404 escaped, so the IDE shows the run failed")
                    .isEqualTo("FAILED");
            assertThat(events.getFirst().bugs()).extracting(bug -> bug.id() + " " + bug.verdict())
                    .isEqualTo(printedVerdicts(printed))
                    .containsExactly("bug-answers-200 CAUGHT", "bug-answers-404 ESCAPED", "bug-answers-500 CAUGHT");
        }
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-19")
    void theRealEngineRecordsAHiddenBugByItsIdOnlyEvenWhenTheListingDescribesIt() {
        try (StubServer stub = StubServer.start()) {
            stub.listing("rest-assured/01-first-request/exercise-1",
                    "[{\"id\":\"bug-answers-404\",\"hidden\":true,\"description\":\"SECRET DESCRIPTION\","
                    + "\"category\":\"SECRET CATEGORY\",\"hint\":\"SECRET HINT\"}]");

            gradeWithTheRealEngine(stub, GradedFixtures.Sharp.class);

            assertThat(WrittenEvents.testFinished(home)).singleElement()
                    .satisfies(event -> assertThat(event.bugs())
                            .containsExactly(new BugResult("bug-answers-404", Verdict.ESCAPED, true, null, null)));
            assertThat(WrittenEvents.lines(home)).singleElement().asString().doesNotContain("SECRET");
            assertThat(warnings).isEmpty();
        }
    }

    @Test
    void theRealEngineRecordsARunWhoseOnlyEscapedBugIsHiddenAsFailed() {
        try (StubServer stub = StubServer.start()) {
            stub.listing("rest-assured/01-first-request/exercise-1", "[{\"id\":\"bug-answers-404\",\"hidden\":true}]");

            gradeWithTheRealEngine(stub, GradedFixtures.Sharp.class);

            assertThat(WrittenEvents.testFinished(home)).singleElement()
                    .extracting(TestFinished::status, event -> event.bugs().getFirst().verdict())
                    .as("a hidden bug that escapes fails the run like any other")
                    .containsExactly("FAILED", Verdict.ESCAPED);
        }
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-17")
    void aDiagnosisIsRecordedUnderItsOwnItemAndNeverAsTheExercise() {
        try (StubServer stub = StubServer.start()) {
            stub.listing("rest-assured/01-first-request/exercise-1",
                    "[{\"id\":\"bug-answers-200\",\"hidden\":false,\"hint\":\"It said 200.\"}]");
            stub.answer("bug-answers-200", 200);

            gradeWithTheRealEngine(stub, GradedFixtures.Diagnosis.class);

            assertThat(WrittenEvents.testFinished(home))
                    .extracting(TestFinished::item, TestFinished::status)
                    .containsExactly(tuple("rest-assured/01-first-request/red-test-1", "PASSED"));
            assertThat(WrittenEvents.testFinished(home).getFirst().bugs())
                    .extracting(BugResult::id, BugResult::verdict)
                    .containsExactly(tuple("bug-answers-200", Verdict.CAUGHT));
        }
    }

    /** Runs the fixture through the real engine against the stub and returns what it printed. */
    String gradeWithTheRealEngine(StubServer stub, Class<?> fixture) {
        String noServer = System.getProperty(ServerUrl.PROPERTY);
        PrintStream previousOut = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setProperty(ServerUrl.PROPERTY, stub.url());
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            NestedLauncher.run(listener(), fixture);
        } finally {
            System.setOut(previousOut);
            restore(noServer);
        }
        return printed.toString(StandardCharsets.UTF_8);
    }

    // The fixture bug IDs and the bug-free Shelf's row both start with "bug-", so a bug's row is told by its verdict.
    static List<String> printedVerdicts(String printed) {
        return printed.lines()
                .filter(line -> line.startsWith("  bug-"))
                .map(line -> line.strip().split("\s+"))
                .filter(words -> isVerdict(words[1]))
                .map(words -> words[0] + " " + words[1])
                .toList();
    }

    private static boolean isVerdict(String word) {
        return List.of(Verdict.values()).stream().anyMatch(verdict -> verdict.name().equals(word));
    }

    static void restore(String previousUrl) {
        if (previousUrl == null) {
            System.clearProperty(ServerUrl.PROPERTY);
        } else {
            System.setProperty(ServerUrl.PROPERTY, previousUrl);
        }
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aRowThatFailedOnTheCorrectBuildKeepsTheEventFailedEvenWithVerdictsOnTheExercise() {
        NestedLauncher.run(listener(), FixtureLessons.ParameterizedFailingRowWithVerdicts.class);

        TestFinished event = WrittenEvents.testFinished(home).getFirst();
        assertThat(event.status()).as("status after row 2 failed against the bug-free Shelf").isEqualTo("FAILED");
        assertThat(event.error()).isEqualTo(new ErrorInfo("AssertionFailedError: row 2 ==> expected: <0> but was: <1>"));
        assertThat(event.bugs()).isEmpty();
        assertThat(warnings).singleElement().asString()
                .contains("rest-assured/03-collections-and-pagination/exercise-6", "GRADER-RULE-1");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aRowThatWasAbortedKeepsTheEventFromPassingEvenWithVerdictsOnTheExercise() {
        NestedLauncher.run(listener(), FixtureLessons.ParameterizedAbortedRowWithVerdicts.class);

        TestFinished event = WrittenEvents.testFinished(home).getFirst();
        assertThat(event.status()).as("the exercise's own node failed after its last row, so FAILED wins over ABORTED")
                .isEqualTo("FAILED");
        assertThat(event.bugs()).isEmpty();
        assertThat(warnings).singleElement().asString()
                .contains("rest-assured/03-collections-and-pagination/exercise-7", "GRADER-RULE-1");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aBugEntryThatARowPublishesIsDroppedAndWarnsOnce() {
        NestedLauncher.run(listener(), FixtureLessons.ParameterizedRowReportsABug.class);

        TestFinished event = WrittenEvents.testFinished(home).getFirst();
        assertThat(event.bugs()).as("the bugs of an exercise come from its own node only").isEmpty();
        assertThat(event.status()).isEqualTo("PASSED");
        assertThat(warnings).singleElement().asString()
                .contains("rest-assured/03-collections-and-pagination/exercise-8", "bug-from-a-row");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void theRealEngineRecordsOneCaughtVerdictPerBugForAParameterizedExerciseWithACrashedRow() {
        try (StubServer stub = StubServer.start()) {
            stub.listing("rest-assured/01-first-request/exercise-1",
                    "[{\"id\":\"bug-answers-200\",\"hidden\":false,\"hint\":\"It said 200.\"}]");
            stub.answer("bug-answers-200", 200);

            gradeWithTheRealEngine(stub, GradedFixtures.OneRowChecksAndOneCrashes.class);

            assertThat(WrittenEvents.testFinished(home)).singleElement().satisfies(event -> {
                assertThat(event.status()).isEqualTo("PASSED");
                assertThat(event.bugs()).containsExactly(new BugResult("bug-answers-200", Verdict.CAUGHT, false,
                        null, "status of GET /answer in row 1 ==> expected: <404> but was: <200>"));
            });
            assertThat(WrittenEvents.lines(home)).singleElement().asString().as("the event has no row field")
                    .doesNotContain("\"row");
            assertThat(warnings).isEmpty();
        }
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void theRealEngineRecordsTheMessageOfACaughtBugAsFailure() {
        try (StubServer stub = StubServer.start()) {
            stub.listing("rest-assured/01-first-request/exercise-1",
                    "[{\"id\":\"bug-answers-200\",\"hidden\":false,\"hint\":\"It said 200.\"},"
                    + "{\"id\":\"bug-answers-500\",\"hidden\":true}]");
            stub.answer("bug-answers-200", 200);
            stub.answer("bug-answers-500", 500);

            gradeWithTheRealEngine(stub, GradedFixtures.Sharp.class);

            assertThat(WrittenEvents.testFinished(home)).singleElement().satisfies(event -> assertThat(event.bugs())
                    .containsExactly(new BugResult("bug-answers-200", Verdict.CAUGHT, false, null,
                                    "status of GET /answer ==> expected: <404> but was: <200>"),
                            new BugResult("bug-answers-500", Verdict.CAUGHT, true, null, null)));
            assertThat(warnings).isEmpty();
        }
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void aHiddenBugWithAMessageKeepsTheBugDropsTheMessageAndWarnsOnce() {
        NestedLauncher.run(listener(), FixtureLessons.CaughtMessages.class);

        assertThat(WrittenEvents.testFinished(home).getFirst().bugs()).containsExactly(
                new BugResult("bug-visible", Verdict.CAUGHT, false, null, "expected: <404> but was: <200>"),
                new BugResult("bug-hidden", Verdict.CAUGHT, true, null, null));
        assertThat(WrittenEvents.lines(home)).singleElement().asString().doesNotContain("SECRET");
        assertThat(warnings).singleElement().asString().contains("bug-hidden", "FUNCTIONAL-REQUIREMENT-46");
    }

    @Test
    void aParameterizedLessonWhoseRowsAllPassWritesOnePassedEvent() {
        NestedLauncher.run(listener(), FixtureLessons.ParameterizedAllPass.class);

        assertThat(WrittenEvents.testFinished(home))
                .extracting(TestFinished::item, TestFinished::status, TestFinished::error)
                .containsExactly(tuple("rest-assured/03-collections-and-pagination/exercise-3", "PASSED", null));
    }

    @Test
    void failedAndAbortedLessonsCarryTheirStatusAndTheFirstFailure() {
        NestedLauncher.run(listener(), FixtureLessons.FailingAndAborted.class);

        assertThat(WrittenEvents.testFinished(home))
                .extracting(TestFinished::item, TestFinished::status, TestFinished::error)
                .containsExactlyInAnyOrder(
                        tuple("rest-assured/01-first-request/exercise-1", "FAILED",
                                new ErrorInfo("AssertionFailedError: expected: <200> but was: <404>")),
                        tuple("rest-assured/01-first-request/example-1", "ABORTED",
                                new ErrorInfo("TestAbortedException: Assumption failed: server is down")));
    }

    @Test
    void eventsCarryTheEnvelopeOfThisJvm() {
        NestedLauncher.run(listener(), FixtureLessons.FiveLessons.class);

        List<TestFinished> events = WrittenEvents.testFinished(home);
        assertThat(events).hasSize(5);
        assertThat(events).allSatisfy(event -> {
            assertThat(event.envelope().source()).isEqualTo("ide");
            assertThat(event.envelope().session()).isEqualTo(AcademyListener.SESSION);
            assertThat(event.durationMs()).isNotNegative();
        });
        assertThat(events).extracting(TestFinished::id).doesNotHaveDuplicates();
    }

    @Test
    void aMalformedItemIdWritesNothingAndWarnsOnce() {
        LaunchOutcome ide = NestedLauncher.run(listener(), FixtureLessons.MalformedId.class);

        assertThat(ide.only().status()).isEqualTo(TestExecutionResult.Status.FAILED);
        assertThat(WrittenEvents.lines(home)).isEmpty();
        assertThat(warnings).singleElement().asString().contains("rest-assured/3/example");
    }

    @Test
    void aHiddenBugWithAHintKeepsTheBugDropsTheHintAndWarnsOnce() {
        NestedLauncher.run(listener(), FixtureLessons.HiddenHint.class);

        assertThat(WrittenEvents.testFinished(home).getFirst().bugs())
                .containsExactly(new BugResult("bug-hidden", Verdict.ESCAPED, true, null, null));
        assertThat(warnings).singleElement().asString().contains("bug-hidden").contains("GRADER-RULE-5");
    }

    @Test
    void aRepeatedBugIdKeepsTheFirstEntryAndWarnsOnce() {
        NestedLauncher.run(listener(), FixtureLessons.RepeatedBug.class);

        assertThat(WrittenEvents.testFinished(home).getFirst().bugs())
                .containsExactly(new BugResult("bug-twice", Verdict.CAUGHT, false, null, null));
        assertThat(warnings).singleElement().asString().contains("bug-twice").contains("kept the first");
    }

    @Test
    void anUnknownVerdictDropsThatEntryAndWarnsOnce() {
        NestedLauncher.run(listener(), FixtureLessons.UnknownVerdict.class);

        assertThat(WrittenEvents.testFinished(home).getFirst().bugs())
                .containsExactly(new BugResult("bug-good", Verdict.CAUGHT, false, null, null));
        assertThat(warnings).singleElement().asString().contains("bug-odd").contains("MAYBE");
    }

    @Test
    void aHomeThatCannotBeWrittenLeavesTheTestResultUnchangedAndWarnsOnce() throws IOException {
        Path notAFolder = Files.writeString(home.resolve("not-a-folder"), "x");

        LaunchOutcome ide = NestedLauncher.run(listener(notAFolder, notifier), FixtureLessons.ThreeBugs.class);

        assertThat(ide.only().status()).isEqualTo(TestExecutionResult.Status.SUCCESSFUL);
        assertThat(warnings).singleElement().asString().contains("Your test result is not affected");
        assertThat(notifier.ids).isEmpty();
    }

    @Test
    void anExceptionInsideTheListenerLeavesTheTestResultUnchangedAndWarnsOnce() {
        LaunchOutcome ide = NestedLauncher.run(listener(new BrokenNotifier()),
                FixtureLessons.FailingAndAborted.class);

        assertThat(ide.tests).extracting(NestedLauncher.Finished::status).containsExactlyInAnyOrder(
                TestExecutionResult.Status.FAILED, TestExecutionResult.Status.ABORTED);
        assertThat(WrittenEvents.testFinished(home)).hasSize(2);
        assertThat(warnings).hasSize(2).allSatisfy(warning -> assertThat(warning)
                .contains("notifier broke").contains("Your test result is not affected"));
    }

    @Test
    void eachWrittenEventIsNotifiedOnceWithItsIdAndTheRequiredHeaders() {
        try (StubServer server = StubServer.start()) {
            HttpNotifier http = new HttpNotifier(() -> Optional.of(server.url()), warnings::add);

            NestedLauncher.run(listener(http), FixtureLessons.FiveLessons.class);

            List<TestFinished> events = WrittenEvents.testFinished(home);
            List<StubServer.Request> notifies = server.requestsTo("/api/events/notify");
            assertThat(notifies).hasSize(5).allSatisfy(request -> {
                assertThat(request.method()).isEqualTo("POST");
                assertThat(request.header("Content-Type")).contains("application/json");
                assertThat(request.header("X-Academy-Client")).contains("academy-junit");
                assertThat(request.header("Origin")).contains(server.url());
            });
            assertThat(notifies).extracting(StubServer.Request::body).containsExactlyInAnyOrderElementsOf(
                    events.stream().map(event -> "{\"id\":\"" + event.id() + "\"}").toList());
            assertThat(server.requests()).hasSize(5);
            assertThat(warnings).isEmpty();
        }
    }

    @Test
    void withNoServerToTellNothingIsSaidAndTheEventsAreStillWritten() {
        HttpNotifier http = new HttpNotifier(Optional::empty, warnings::add);

        NestedLauncher.run(listener(http), FixtureLessons.FiveLessons.class);
        http.awaitInFlight(Duration.ofSeconds(5));

        assertThat(WrittenEvents.testFinished(home)).as("events written").hasSize(5);
        assertThat(warnings).as("warnings").isEmpty();
    }

    @Test
    void anUnreachableServerGivesOneWarningForManyTestsAndTheEventsAreStillWritten() {
        String url = "http://127.0.0.1:" + StubServer.closedPort();
        HttpNotifier http = new HttpNotifier(() -> Optional.of(url), warnings::add);
        AcademyListener listener = listener(http);

        NestedLauncher.run(listener, FixtureLessons.FiveLessons.class);
        NestedLauncher.run(listener, FixtureLessons.ExampleAndTheory.class);
        http.awaitInFlight(Duration.ofSeconds(5));

        assertThat(WrittenEvents.testFinished(home)).hasSize(7);
        assertThat(warnings).containsExactly("Kalinka server not reachable at " + url
                + "; results are saved and will show when it starts.");
    }

    @Test
    void aNonLoopbackServerUrlGivesOneWarningAndNoNotify() {
        HttpNotifier http = new HttpNotifier(() -> Optional.of("http://example.com:8080"), warnings::add);

        NestedLauncher.run(listener(http), FixtureLessons.FiveLessons.class);

        assertThat(WrittenEvents.testFinished(home)).hasSize(5);
        assertThat(warnings).singleElement().asString().contains("example.com").contains("not a loopback URL");
    }

    @Test
    void theJunitPlatformFindsTheListenerThroughServiceLoader() {
        List<String> found = ServiceLoader.load(TestExecutionListener.class).stream()
                .map(provider -> provider.type().getName())
                .toList();

        assertThat(found).contains(AcademyListener.class.getName());
    }
}
