package academy.junit.spi;

import academy.junit.AcademyListener;
import academy.junit.LaunchOutcome;
import academy.junit.NestedLauncher;
import academy.junit.StubServer;
import academy.junit.fixtures.FixtureLessons;
import academy.junit.fixtures.ShelfLessons;
import academy.shelf.http.ShelfHttpServer;
import academy.testkit.TestCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestExecutionResult;

import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The in-process fallback with the real engine, the real listener and the real Shelf on the
 * JDK HTTP server: lesson tests run through a nested JUnit Launcher as an IDE runs them, with a
 * default address this test chooses, never port 8080. The exercises and their verdict lines are
 * the ones GradedExerciseIT grades on the Kalinka server.
 */
class InProcessShelfFallbackIT {

    final List<String> notes = new CopyOnWriteArrayList<>();
    final List<String> warnings = new CopyOnWriteArrayList<>();
    String previousUrl;

    @BeforeEach
    void noExplicitAddress() {
        previousUrl = System.getProperty(ServerUrl.PROPERTY);
        System.clearProperty(ServerUrl.PROPERTY);
    }

    @AfterEach
    void backToTheJvmDefault() {
        ShelfAddress.useTheJvmDefault();
        if (previousUrl == null) {
            System.clearProperty(ServerUrl.PROPERTY);
        } else {
            System.setProperty(ServerUrl.PROPERTY, previousUrl);
        }
    }

    ShelfAddress defaultAddressIs(String base) {
        return defaultAddressIs(base, ShelfAddress.IN_PROCESS_SHELF);
    }

    ShelfAddress defaultAddressIs(String base, String shelfClass) {
        ShelfAddress address = new ShelfAddress(ServerUrl.parse(base), shelfClass, notes::add, warnings::add);
        ShelfAddress.useForThisJvm(address);
        return address;
    }

    static String nothingListening() {
        return "http://127.0.0.1:" + StubServer.closedPort();
    }

    /** One test run as the IDE starts it, with the listener every learner's JVM loads. */
    static LaunchOutcome grade(Class<?>... lessons) {
        return NestedLauncher.run(List.of(new AcademyListener()), lessons);
    }

    static List<String> verdicts(LaunchOutcome outcome) {
        return outcome.reportEntries.stream()
                .map(entry -> entry.get(BugReportKeys.ID) + "=" + entry.get(BugReportKeys.VERDICT))
                .toList();
    }

    @TestCase("TEST-CONDITION-GRADER-09")
    @Test
    void withNoServerTheInProcessShelfGradesEachExerciseAsTheKalinkaServerDoes() {
        defaultAddressIs(nothingListening());

        LaunchOutcome sharp = grade(ShelfLessons.Sharp.class);
        LaunchOutcome notTwoHundred = grade(ShelfLessons.NotTwoHundred.class);
        LaunchOutcome assertsNothing = grade(ShelfLessons.AssertsNothing.class);

        assertThat(verdicts(sharp)).as("verdicts of the sharp test").isEqualTo(ShelfLessons.Sharp.VERDICTS);
        assertThat(sharp.only().status()).as("the sharp test").isEqualTo(TestExecutionResult.Status.SUCCESSFUL);
        assertThat(verdicts(notTwoHundred)).as("verdicts of the not-200 test")
                .isEqualTo(ShelfLessons.NotTwoHundred.VERDICTS);
        assertThat(verdicts(assertsNothing)).as("verdicts of the bad example")
                .isEqualTo(ShelfLessons.AssertsNothing.VERDICTS);
        assertThat(notes).as("one note per test run").hasSize(3).containsOnly(ShelfAddressTest.NO_SERVER);
        assertThat(warnings).as("warnings").isEmpty();
    }

    @TestCase("TEST-CONDITION-GRADER-10")
    @Test
    void anotherProgramOnTheDefaultAddressGetsOneWarningAndTheInProcessShelfGrades() {
        try (StubServer other = StubServer.start()) {
            defaultAddressIs(other.url());

            LaunchOutcome sharp = grade(ShelfLessons.Sharp.class);

            assertThat(verdicts(sharp)).as("verdicts of the sharp test").isEqualTo(ShelfLessons.Sharp.VERDICTS);
            assertThat(warnings).as("warnings").singleElement().asString()
                    .startsWith("Kalinka: a program that is not Kalinka answers at " + other.url() + ",");
            assertThat(notes).as("notes").isEmpty();
        }
    }

    @Test
    void anotherProgramOnTheDefaultAddressNeverSeesCredentials() {
        try (StubServer other = StubServer.start()) {
            defaultAddressIs(other.url());

            grade(ShelfLessons.Sharp.class);

            assertThat(other.requests()).as("requests that reached the other program").singleElement()
                    .satisfies(request -> {
                        assertThat(request.path()).as("path").isEqualTo("/actuator/health");
                        assertThat(request.header("Authorization")).as("Authorization").isEmpty();
                    });
        }
    }

    @Test
    void theWholeRunUsesOneAddress() {
        defaultAddressIs(nothingListening());

        LaunchOutcome run = grade(ShelfLessons.Sharp.class, ShelfLessons.NotTwoHundred.class,
                ShelfLessons.AssertsNothing.class);

        assertThat(run.tests).as("graded exercises").hasSize(3);
        assertThat(notes).as("notes for one run of three exercises").hasSize(1);
    }

    @Test
    void theEndOfTheRunClosesTheShelfAndLeavesNoServerThread() throws Exception {
        ShelfAddress address = defaultAddressIs(nothingListening());
        ServerUrl inProcess = address.url();

        grade(ShelfLessons.Sharp.class);

        HttpRequest bookOne = HttpRequest.newBuilder(URI.create(inProcess.base() + "/shelf/books/1")).build();
        assertThatThrownBy(() -> HttpClient.newHttpClient().send(bookOne, HttpResponse.BodyHandlers.discarding()))
                .as("the in-process Shelf after the run").isInstanceOf(ConnectException.class);
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.getName().equals("HTTP-Dispatcher")) {
                thread.join(Duration.ofSeconds(5));
            }
        }
        assertThat(Thread.getAllStackTraces().keySet()).as("server threads left after the run")
                .noneMatch(thread -> thread.getName().equals("HTTP-Dispatcher") && thread.isAlive());
    }

    @Test
    void anExplicitAddressThatFailsKeepsTodaysErrorAndNeverFallsBack() {
        ShelfAddress address = defaultAddressIs(nothingListening());
        String explicit = nothingListening();
        System.setProperty(ServerUrl.PROPERTY, explicit);

        NestedLauncher.Finished sharp = grade(ShelfLessons.Sharp.class).only();

        assertThat(sharp.status()).as("the sharp test").isEqualTo(TestExecutionResult.Status.FAILED);
        assertThat(sharp.throwable()).get().asString()
                .contains("Kalinka could not reach its server at " + explicit + ", so this test cannot be graded.");
        assertThat(address.hasResolved()).as("the default address was checked").isFalse();
        assertThat(notes).as("notes").isEmpty();
        assertThat(warnings).as("warnings").isEmpty();
    }

    @Test
    void withoutTheShelfOneMessageSaysHowToStartTheServerAndTheTestFailsAsWithNoServer() {
        String nothing = nothingListening();
        defaultAddressIs(nothing, "academy.shelf.http.NoSuchShelf");

        NestedLauncher.Finished sharp = grade(ShelfLessons.Sharp.class).only();

        assertThat(sharp.status()).as("the sharp test").isEqualTo(TestExecutionResult.Status.FAILED);
        assertThat(sharp.throwable()).get().asString()
                .contains("Kalinka could not reach its server at " + nothing + ", so this test cannot be graded.");
        assertThat(warnings).as("warnings").singleElement().asString()
                .contains("this project cannot start the built-in Shelf");
    }

    /** The listener's notifier tells the address the tests use, so the other program sits at its address too. */
    @Test
    void withoutTheShelfAnotherProgramOnTheDefaultAddressGetsNothingAfterTheCheck() {
        try (StubServer other = StubServer.start()) {
            defaultAddressIs(other.url(), "academy.shelf.http.NoSuchShelf");

            NestedLauncher.Finished sharp = grade(ShelfLessons.Sharp.class).only();

            assertThat(sharp.status()).as("the sharp test").isEqualTo(TestExecutionResult.Status.FAILED);
            assertThat(sharp.throwable()).get().asString().contains("this project cannot start the built-in Shelf");
            assertThat(other.requestsTo("/api/events/notify")).as("notifies that reached the other program").isEmpty();
            assertThat(other.requests()).as("requests that reached the other program").singleElement()
                    .satisfies(request -> assertThat(request.path()).as("path").isEqualTo("/actuator/health"));
        }
    }

    @Test
    void theKalinkaServerOnTheDefaultAddressIsToldAboutEachResult() {
        try (StubServer kalinka = StubServer.start()) {
            kalinka.identifyAs("kalinka");
            defaultAddressIs(kalinka.url());

            grade(FixtureLessons.FiveLessons.class);

            assertThat(kalinka.requestsTo("/api/events/notify")).as("notifies to the Kalinka server").hasSize(5);
        }
    }

    @Test
    void theShelfTheEngineLooksForIsTheJdkHttpServerOfAcademyShelf() throws Exception {
        assertThat(Class.forName(ShelfAddress.IN_PROCESS_SHELF)).isEqualTo(ShelfHttpServer.class);
    }
}
