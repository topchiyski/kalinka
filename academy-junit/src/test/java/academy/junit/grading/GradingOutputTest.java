package academy.junit.grading;

import academy.junit.NestedLauncher;
import academy.junit.StubServer;
import academy.junit.fixtures.GradedFixtures;
import academy.junit.spi.CurrentBug;
import academy.junit.spi.ServerUrl;
import academy.testkit.TestCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static academy.junit.grading.FeedbackTest.row;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a graded run puts on the learner's console, word for word, and the one line it logs for the server's file.
 * The log line is at debug level, below what the console shows.
 */
class GradingOutputTest {

    static final String EXERCISE = "rest-assured/01-first-request/exercise-1";

    StubServer stub;
    String previousUrl;
    PrintStream previousOut;
    PrintStream previousErr;
    Logger graderLogger;
    Level previousLevel;
    List<LogRecord> logged;
    Handler keeper;

    @BeforeEach
    void startTheStubAndKeepTheLog() {
        stub = StubServer.start();
        stub.answer("bug-answers-200", 200);
        stub.listing(EXERCISE, "[" + PlantedBugExtensionTest.CAUGHT_BY_200 + ","
                + PlantedBugExtensionTest.ESCAPES_AS_404 + "]");
        previousUrl = System.getProperty(ServerUrl.PROPERTY);
        System.setProperty(ServerUrl.PROPERTY, stub.url());
        previousOut = System.out;
        previousErr = System.err;
        graderLogger = Logger.getLogger(PlantedBugExtension.class.getName());
        previousLevel = graderLogger.getLevel();
        logged = new CopyOnWriteArrayList<>();
        keeper = new KeepingHandler(logged);
        graderLogger.setLevel(Level.FINE);
        graderLogger.addHandler(keeper);
    }

    @AfterEach
    void stopTheStubAndRestoreTheLog() {
        graderLogger.removeHandler(keeper);
        graderLogger.setLevel(previousLevel);
        System.setOut(previousOut);
        System.setErr(previousErr);
        CurrentBug.clear();
        if (previousUrl == null) {
            System.clearProperty(ServerUrl.PROPERTY);
        } else {
            System.setProperty(ServerUrl.PROPERTY, previousUrl);
        }
        stub.close();
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-14")
    void aGradedRunPrintsItsBlockWordForWordAndNothingOnTheErrorStream() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));

        NestedLauncher.run(Map.of(), List.of(), GradedFixtures.Sharp.class);
        System.setOut(previousOut);
        System.setErr(previousErr);

        String block = String.join(System.lineSeparator(),
                row("bug-free Shelf", "PASS"),
                row("bug-answers-200", "CAUGHT   " + PlantedBugExtensionTest.CAUGHT_MESSAGE),
                row("bug-answers-404", "ESCAPED  Hint: Look past the status."),
                "Lesson 01, exercise 1: 1 of 2 bugs caught") + System.lineSeparator();
        assertThat(out.toString(StandardCharsets.UTF_8)).as("the learner's console").isEqualTo(block);
        assertThat(err.toString(StandardCharsets.UTF_8)).as("the error stream").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-05")
    void aGradedRunLogsOneDebugLineWithTheItemAndItsCounts() {
        runQuietly(GradedFixtures.Sharp.class);

        assertThat(graderLines()).singleElement()
                .satisfies(record -> assertThat(record.getLevel()).as("level").isEqualTo(Level.FINE))
                .satisfies(record -> assertThat(text(record)).as("message")
                        .matches("graded " + EXERCISE + ": 1 caught, 1 escaped, 0 errored in \\d+ ms"));
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-05")
    void anErroredBugIsCountedApartFromTheEscapedOnes() {
        runQuietly(GradedFixtures.CrashesUnderABug.class);

        assertThat(graderLines()).singleElement().extracting(GradingOutputTest::text).asString()
                .matches("graded " + EXERCISE + ": 0 caught, 1 escaped, 1 errored in \\d+ ms");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-05")
    void theLoggedTimeIsNoLongerThanTheWholeRun() {
        long started = System.nanoTime();
        runQuietly(GradedFixtures.Sharp.class);
        long wholeRun = Duration.ofNanos(System.nanoTime() - started).toMillis();

        Matcher time = Pattern.compile("in (\\d+) ms$").matcher(text(graderLines().getFirst()));
        assertThat(time.find()).as("a time in the grader line").isTrue();
        assertThat(Long.parseLong(time.group(1))).as("logged milliseconds").isBetween(0L, wholeRun);
    }

    private void runQuietly(Class<?> fixture) {
        System.setOut(new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
        try {
            NestedLauncher.run(Map.of(), List.of(), fixture);
        } finally {
            System.setOut(previousOut);
        }
    }

    private List<LogRecord> graderLines() {
        return logged.stream().filter(record -> text(record).startsWith("graded ")).toList();
    }

    // The line as a log file writes it: the record keeps the pattern and its values apart.
    private static String text(LogRecord record) {
        return new SimpleFormatter().formatMessage(record);
    }

    // Keeps every record the grading extension's logger publishes, so a test can read what the grading logged.
    private static final class KeepingHandler extends Handler {

        private final List<LogRecord> kept;

        private KeepingHandler(List<LogRecord> kept) {
            this.kept = kept;
        }

        @Override
        public void publish(LogRecord record) {
            kept.add(record);
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }
}
