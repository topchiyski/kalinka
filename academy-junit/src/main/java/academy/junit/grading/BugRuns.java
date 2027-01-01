package academy.junit.grading;

import academy.junit.grading.GradingRules.Outcome;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.TestExecutionResult.Status;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import static org.junit.platform.engine.discovery.DiscoverySelectors.selectUniqueId;
import static org.junit.platform.launcher.EngineFilter.includeEngines;
import static org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request;

/**
 * Runs one test once against one planted bug.
 * It uses a nested JUnit Launcher, Jupiter only, with a new test instance and its full lifecycle; no listener is
 * auto-registered, so a bug run never records a result of its own (TEST-CONDITION-GRADER-11), and parallel execution is
 * off.
 */
final class BugRuns {

    // Marks the nested request, so PlantedBugExtension never grades inside a bug run. The
    // value is new in every JVM: JUnit also reads configuration parameters from system
    // properties, and a known value there would switch grading off.
    private static final String BUG_RUN = "academy.grading.bugRun";
    private static final String BUG_RUN_TOKEN = UUID.randomUUID().toString();
    /** TEST-CONDITION-GRADER-05: each bug run has 10 seconds. */
    static final Duration TIME_LIMIT = Duration.ofSeconds(10);
    private static final String JUPITER = "junit-jupiter";

    /** How a bug run ended, with what it threw; a test that did not run may carry its container's failure. */
    record BugRun(Outcome outcome, Optional<Throwable> failure) {
    }

    private final BugTarget target;
    private final Duration timeLimit;
    private final Launcher launcher = LauncherFactory.create(LauncherConfig.builder()
            .enableTestExecutionListenerAutoRegistration(false)
            .build());

    BugRuns(BugTarget target, Duration timeLimit) {
        this.target = target;
        this.timeLimit = timeLimit;
    }

    /** True inside a bug run that this JVM started. */
    static boolean isBugRun(ExtensionContext context) {
        return context.getConfigurationParameter(BUG_RUN).filter(BUG_RUN_TOKEN::equals).isPresent();
    }

    /**
     * Runs the test with the bug selected for every request of this JVM, and clears it after. A
     * plain test gives one run; a parameterized test gives one run per row, in order (FUNCTIONAL-REQUIREMENT-14).
     */
    List<BugRun> run(UniqueId test, PlantedBug bug) {
        UniqueId jupiterTest = fromJupiterEngine(test);
        NodeRecorder recorder = new NodeRecorder(jupiterTest);
        target.select(bug);
        try {
            launcher.execute(discovery(jupiterTest), recorder);
        } finally {
            target.clearSelection();
        }
        recorder.trouble().ifPresent(trouble -> {
            throw trouble;
        });
        return recorder.runs();
    }

    private LauncherDiscoveryRequest discovery(UniqueId test) {
        return request()
                .selectors(selectUniqueId(test))
                .filters(includeEngines(JUPITER))
                .configurationParameter(BUG_RUN, BUG_RUN_TOKEN)
                .configurationParameter("junit.jupiter.execution.parallel.enabled", "false")
                .configurationParameter("junit.jupiter.execution.timeout.default", timeLimit.toMillis() + " ms")
                .configurationParameter("junit.jupiter.execution.timeout.thread.mode.default", "SEPARATE_THREAD")
                .build();
    }

    /** The test's ID from its Jupiter engine segment on, so a test started by a suite reruns too. */
    static UniqueId fromJupiterEngine(UniqueId test) {
        List<UniqueId.Segment> segments = test.getSegments();
        int engine = segments.size() - 1;
        while (engine > 0 && !isJupiterEngine(segments.get(engine))) {
            engine--;
        }
        UniqueId id = UniqueId.forEngine(JUPITER);
        for (UniqueId.Segment segment : segments.subList(engine + 1, segments.size())) {
            id = id.append(segment);
        }
        return id;
    }

    private static boolean isJupiterEngine(UniqueId.Segment segment) {
        return segment.getType().equals("engine") && segment.getValue().equals(JUPITER);
    }

    // Collects what one bug run reports about its test.
    // It keeps the result of the one test node, of its rows when it is a parameterized test, the first container
    // failure, and any trouble.
    private static final class NodeRecorder implements TestExecutionListener {

        private final UniqueId test;
        private final List<TestExecutionResult> rows = new CopyOnWriteArrayList<>();
        private volatile TestExecutionResult testNode;
        private volatile Throwable containerFailure;

        NodeRecorder(UniqueId test) {
            this.test = test;
        }

        @Override
        public void executionFinished(TestIdentifier node, TestExecutionResult ended) {
            if (node.getUniqueIdObject().equals(test)) {
                testNode = ended;
            } else if (node.getParentIdObject().filter(test::equals).isPresent()) {
                rows.add(ended);
            } else if (containerFailure == null && ended.getThrowable().isPresent()) {
                containerFailure = ended.getThrowable().get();
            }
        }

        /**
         * One run per row, then the test node itself when it has no rows or failed after them,
         * for example because its row source crashed: a template that failed is never a pass.
         */
        List<BugRun> runs() {
            List<BugRun> runs = new ArrayList<>(rows.stream().map(NodeRecorder::runOfRow).toList());
            Optional<TestExecutionResult> node = Optional.ofNullable(testNode);
            if (runs.isEmpty() || node.filter(ended -> ended.getStatus() != Status.SUCCESSFUL).isPresent()) {
                Optional<Throwable> failure = node.flatMap(TestExecutionResult::getThrowable)
                        .or(() -> Optional.ofNullable(containerFailure));
                runs.add(new BugRun(GradingRules.classifyNode(node), failure));
            }
            return List.copyOf(runs);
        }

        private static BugRun runOfRow(TestExecutionResult row) {
            return new BugRun(GradingRules.classifyNode(Optional.of(row)), row.getThrowable());
        }

        /** Kalinka's own trouble inside the bug run, for example a failed reset: never a verdict. */
        Optional<ShelfTrouble> trouble() {
            return Stream.concat(Stream.ofNullable(testNode), rows.stream())
                    .flatMap(ended -> ended.getThrowable().stream())
                    .filter(ShelfTrouble.class::isInstance)
                    .map(ShelfTrouble.class::cast)
                    .findFirst();
        }
    }
}
