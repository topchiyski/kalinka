package academy.restassured.content;

import academy.core.event.Verdict;
import academy.junit.Lesson;
import academy.junit.spi.BugReportKeys;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherFactory;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import static org.junit.platform.engine.discovery.ClassNameFilter.includeClassNamePatterns;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectMethod;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectPackage;
import static org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request;

/**
 * Runs one lesson test the way an IDE does, through a nested JUnit launcher that registers no
 * listener of its own, so a run records no learner progress. It keeps what the grading engine
 * published for the run and never grades by itself.
 */
final class GradedRunner {

    /** One planted bug's verdict as the engine published it; the hint only for a visible bug that escaped. */
    record BugVerdict(String bug, Verdict verdict, boolean hidden, Optional<String> hint) {
    }

    /** One run of a test: its name, whether it passed, its failure message, and the engine's verdicts in order. */
    record GradedRun(String test, boolean passed, Optional<String> failure, List<BugVerdict> verdicts) {

        /** GRADER-RULE-1: the engine publishes verdicts only after the test passed on the bug-free Shelf. */
        boolean graded() {
            return !verdicts.isEmpty();
        }

        Optional<BugVerdict> verdictOf(String bug) {
            return verdicts.stream().filter(verdict -> verdict.bug().equals(bug)).findFirst();
        }
    }

    private static final Pattern DIAGNOSIS =
            Pattern.compile("[a-z][a-z0-9-]*/[0-9]{2}-[a-z0-9-]+/red-test-[1-9][0-9]*");
    private static final String LESSON_CLASSES = "academy\\.restassured\\.lesson[0-9]{2}\\..*";
    private static final String PROBES = "academy.restassured.content.probes";
    private static final String PROBE_CLASSES = "academy\\.restassured\\.content\\.probes\\..*Probe";

    private GradedRunner() {
    }

    static GradedRun run(Method test) {
        IdeView ide = new IdeView();
        launcher().execute(request().selectors(selectMethod(test.getDeclaringClass(), test)).build(), ide);
        boolean passed = !ide.ended.isEmpty()
                && ide.ended.stream().allMatch(outcome -> outcome.getStatus() == TestExecutionResult.Status.SUCCESSFUL);
        Optional<String> failure = ide.ended.stream().map(TestExecutionResult::getThrowable).flatMap(Optional::stream)
                .map(Throwable::getMessage).filter(Objects::nonNull).findFirst();
        return new GradedRun(nameOf(test), passed, failure,
                ide.bugEntries.stream().map(GradedRunner::verdictOf).toList());
    }

    // What an IDE shows of one run: each test's result and the verdict the engine published for each bug.
    private static final class IdeView implements TestExecutionListener {

        private final List<TestExecutionResult> ended = new CopyOnWriteArrayList<>();
        private final List<Map<String, String>> bugEntries = new CopyOnWriteArrayList<>();

        @Override
        public void executionFinished(TestIdentifier node, TestExecutionResult outcome) {
            if (node.isTest()) {
                ended.add(outcome);
            }
        }

        @Override
        public void reportingEntryPublished(TestIdentifier node, ReportEntry entry) {
            if (entry.getKeyValuePairs().containsKey(BugReportKeys.ID)) {
                bugEntries.add(entry.getKeyValuePairs());
            }
        }
    }

    /** The test methods of the lesson classes ({@code academy.restassured.lesson01} and on), solutions included. */
    static List<Method> lessonTests() {
        return tests("academy.restassured", LESSON_CLASSES);
    }

    /**
     * A red test as the learner gets it: red on purpose, so never a reference solution. Its
     * reference repair carries the same item and lives in a {@code *SolutionTest} class.
     */
    static boolean isShippedDiagnosis(Method test) {
        Lesson lesson = test.getAnnotation(Lesson.class);
        return lesson != null && isDiagnosis(lesson.value())
                && !test.getDeclaringClass().getSimpleName().endsWith("SolutionTest");
    }

    static boolean isDiagnosis(String item) {
        return DIAGNOSIS.matcher(item).matches();
    }

    /** The test methods of the probe classes, one class per planted bug. */
    static List<Method> probeTests() {
        return tests(PROBES, PROBE_CLASSES);
    }

    private static List<Method> tests(String packageName, String classNames) {
        TestPlan plan = launcher().discover(request().selectors(selectPackage(packageName))
                .filters(includeClassNamePatterns(classNames)).build());
        Set<Method> tests = new LinkedHashSet<>();
        for (TestIdentifier root : plan.getRoots()) {
            for (TestIdentifier node : plan.getDescendants(root)) {
                node.getSource().filter(MethodSource.class::isInstance).map(MethodSource.class::cast)
                        .map(MethodSource::getJavaMethod).ifPresent(tests::add);
            }
        }
        return List.copyOf(tests);
    }

    /** A test method by its class name, for the fixtures, which only this package's checks run. */
    static Method testMethod(String className, String methodName) {
        try {
            return Arrays.stream(Class.forName(className).getDeclaredMethods())
                    .filter(method -> method.getName().equals(methodName))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(className + " has no method " + methodName));
        } catch (ClassNotFoundException missing) {
            throw new IllegalArgumentException("No class " + className + " on the content classpath", missing);
        }
    }

    static String nameOf(Method test) {
        return test.getDeclaringClass().getSimpleName() + "#" + test.getName();
    }

    private static BugVerdict verdictOf(Map<String, String> entry) {
        return new BugVerdict(entry.get(BugReportKeys.ID),
                Verdict.valueOf(entry.get(BugReportKeys.VERDICT)),
                Boolean.parseBoolean(entry.get(BugReportKeys.HIDDEN)),
                Optional.ofNullable(entry.get(BugReportKeys.HINT)));
    }

    private static Launcher launcher() {
        // No auto-registered listener: the academy's own listener would record each run as progress.
        return LauncherFactory.create(LauncherConfig.builder()
                .enableTestExecutionListenerAutoRegistration(false)
                .build());
    }
}
