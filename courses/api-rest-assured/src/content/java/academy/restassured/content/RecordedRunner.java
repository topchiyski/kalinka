package academy.restassured.content;

import academy.core.event.Verdict;
import academy.junit.AcademyListener;
import academy.junit.spi.BugReportKeys;
import academy.restassured.content.GradedRunner.BugVerdict;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherFactory;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectMethod;
import static org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request;

/**
 * Runs one lesson test the way an IDE with Kalinka does: through a nested JUnit launcher with the
 * academy's own listener, so the run is recorded in this JVM's academy home, which the content
 * profile keeps under target/. It keeps what the IDE shows for the run and never grades by itself.
 */
final class RecordedRunner {

    private RecordedRunner() {
    }

    static IdeRun run(Method test) {
        IdeView ide = new IdeView(test);
        String printed = launchPrinting(test, ide);
        assertThat(ide.ended).as(() -> GradedRunner.nameOf(test) + " ran " + ide.ended.size() + " times, not once")
                .hasSize(1);
        return new IdeRun(GradedRunner.nameOf(test), ide.ended.getFirst().getStatus(), ide.verdicts, printed);
    }

    /** What an IDE shows for one test method: one outcome and the verdicts the engine published. */
    private static final class IdeView implements TestExecutionListener {

        private final Method test;
        private final AtomicReference<String> lessonNode = new AtomicReference<>();
        private final List<TestExecutionResult> ended = new CopyOnWriteArrayList<>();
        private final List<BugVerdict> verdicts = new CopyOnWriteArrayList<>();

        private IdeView(Method test) {
            this.test = test;
        }

        @Override
        public void executionStarted(TestIdentifier node) {
            // The IDE shows one result per test method: for a parameterized test, its container's, with the
            // rows folded in, as the academy's listener records it.
            if (isNodeOf(node, test)) {
                lessonNode.compareAndSet(null, node.getUniqueId());
            }
        }

        @Override
        public void executionFinished(TestIdentifier node, TestExecutionResult outcome) {
            if (node.getUniqueId().equals(lessonNode.get())) {
                ended.add(outcome);
            }
        }

        @Override
        public void reportingEntryPublished(TestIdentifier node, ReportEntry entry) {
            if (entry.getKeyValuePairs().containsKey(BugReportKeys.ID)) {
                verdicts.add(verdictOf(entry.getKeyValuePairs()));
            }
        }
    }

    private static String launchPrinting(Method test, TestExecutionListener ide) {
        PrintStream console = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            // Auto-registration off, the academy's listener added by hand: one listener records each run.
            LauncherFactory.create(LauncherConfig.builder().enableTestExecutionListenerAutoRegistration(false).build())
                    .execute(request().selectors(selectMethod(test.getDeclaringClass(), test)).build(),
                            ide, new AcademyListener());
        } finally {
            System.setOut(console);
        }
        return printed.toString(StandardCharsets.UTF_8);
    }

    private static boolean isNodeOf(TestIdentifier node, Method test) {
        return node.getSource().filter(MethodSource.class::isInstance).map(MethodSource.class::cast)
                .map(MethodSource::getJavaMethod).filter(test::equals).isPresent();
    }

    private static BugVerdict verdictOf(Map<String, String> entry) {
        return new BugVerdict(entry.get(BugReportKeys.ID),
                Verdict.valueOf(entry.get(BugReportKeys.VERDICT)),
                Boolean.parseBoolean(entry.get(BugReportKeys.HIDDEN)),
                Optional.ofNullable(entry.get(BugReportKeys.HINT)));
    }
}
