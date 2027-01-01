package academy.server.shelf;

import academy.junit.fixtures.ShelfLessons;
import academy.junit.spi.ServerUrl;
import academy.junit.spi.BugReportKeys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request;

/**
 * The real Shelf on a random port, graded by the real engine: lesson tests run through a nested
 * JUnit Launcher exactly as an IDE runs them, and each planted bug of lesson 01 is caught or
 * escapes as the planted-bug catalog intends.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GradedExerciseIT {

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    String previousUrl;

    /** What the IDE saw: the test's result, its report entries and what the run printed. */
    record Graded(TestExecutionResult outcome, List<Map<String, String>> entries, String printed, Duration wallTime) {

        List<String> verdicts() {
            return entries.stream()
                    .map(entry -> entry.get(BugReportKeys.ID) + "=" + entry.get(BugReportKeys.VERDICT))
                    .toList();
        }
    }

    @BeforeEach
    void pointTheEngineAtThisServer() {
        previousUrl = System.getProperty(ServerUrl.PROPERTY);
        System.setProperty(ServerUrl.PROPERTY, "http://127.0.0.1:" + port);
    }

    @AfterEach
    void restoreTheServerUrl() {
        if (previousUrl == null) {
            System.clearProperty(ServerUrl.PROPERTY);
        } else {
            System.setProperty(ServerUrl.PROPERTY, previousUrl);
        }
    }

    Graded grade(Class<?> lesson) {
        Launcher launcher = LauncherFactory.create(LauncherConfig.builder()
                .enableTestExecutionListenerAutoRegistration(false)
                .build());
        IdeView ide = new IdeView();
        PrintStream out = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        long started = System.nanoTime();
        try {
            launcher.execute(request().selectors(selectClass(lesson)).build(), ide);
        } finally {
            System.setOut(out);
        }
        Duration wallTime = Duration.ofNanos(System.nanoTime() - started);
        assertThat(ide.testOutcomes).as("one result per exercise").hasSize(1);
        return new Graded(ide.testOutcomes.getFirst(), List.copyOf(ide.entries),
                printed.toString(StandardCharsets.UTF_8), wallTime);
    }

    // What an IDE keeps of a run: each test's result and every report entry the engine published.
    private static final class IdeView implements TestExecutionListener {

        private final List<TestExecutionResult> testOutcomes = new CopyOnWriteArrayList<>();
        private final List<Map<String, String>> entries = new CopyOnWriteArrayList<>();

        @Override
        public void executionFinished(TestIdentifier node, TestExecutionResult ended) {
            if (node.isTest()) {
                testOutcomes.add(ended);
            }
        }

        @Override
        public void reportingEntryPublished(TestIdentifier node, ReportEntry entry) {
            entries.add(entry.getKeyValuePairs());
        }
    }

    @Test
    void aSharpTestCatchesEveryBugOfTheExercise() {
        Graded graded = grade(ShelfLessons.Sharp.class);

        System.out.println("GradedExerciseIT: the sharp exercise took " + graded.wallTime().toMillis() + " ms");
        System.out.println(graded.printed());
        assertThat(graded.outcome().getStatus()).isEqualTo(TestExecutionResult.Status.SUCCESSFUL);
        assertThat(graded.verdicts()).isEqualTo(ShelfLessons.Sharp.VERDICTS);
        assertThat(graded.printed()).contains("Lesson 01, exercise 1: 4 of 4 bugs caught");
    }

    @Test
    void aTestThatOnlyChecksNotTwoHundredLetsTheWrongErrorsEscape() {
        Graded graded = grade(ShelfLessons.NotTwoHundred.class);

        assertThat(graded.outcome().getStatus()).isEqualTo(TestExecutionResult.Status.FAILED);
        assertThat(graded.verdicts()).isEqualTo(ShelfLessons.NotTwoHundred.VERDICTS);
        assertThat(graded.outcome().getThrowable().orElseThrow().getMessage())
                .contains("Lesson 01, exercise 1: 1 of 4 bugs caught", "lesson-01-missing-500",
                        "lesson-01-missing-204", "lesson-01-hidden-bug-1", "(hidden)")
                .doesNotContain("lesson-01-missing-200-empty");
    }

    @Test
    void aBadExampleThatAssertsNothingLetsBothBugsOfThePairEscape() {
        Graded graded = grade(ShelfLessons.AssertsNothing.class);

        assertThat(graded.outcome().getStatus()).isEqualTo(TestExecutionResult.Status.FAILED);
        assertThat(graded.verdicts()).isEqualTo(ShelfLessons.AssertsNothing.VERDICTS);
        assertThat(graded.entries()).allSatisfy(entry -> assertThat(entry).containsKey(BugReportKeys.HINT));
    }
}
