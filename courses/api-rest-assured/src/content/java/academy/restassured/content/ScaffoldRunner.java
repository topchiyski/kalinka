package academy.restassured.content;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import org.junit.platform.engine.DiscoverySelector;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherFactory;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import static org.junit.platform.engine.discovery.ClassNameFilter.includeClassNamePatterns;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectMethod;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectPackage;
import static org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request;

/**
 * Runs exercise scaffolds the way an IDE does, through a nested JUnit launcher that registers no
 * listener of its own, so a run records no learner progress, and says how each run ended.
 */
final class ScaffoldRunner {

    /** How a scaffold's run ended. A shipped scaffold must end GUIDING. */
    enum Outcome { GUIDING, SETUP_ERROR, WRONG_MESSAGE, PASSED, NOT_FOUND }

    /** An exercise, the class and method of its scaffold, and how to select it. */
    record Scaffold(String exercise, String className, String methodName, DiscoverySelector selector) {

        static Scaffold of(Method method) {
            return new Scaffold(method.getAnnotation(Lesson.class).value(), method.getDeclaringClass().getName(),
                    method.getName(), selectMethod(method.getDeclaringClass(), method));
        }
    }

    private static final String LESSON_CLASSES = "academy\\.restassured\\.lesson[0-9]{2}\\..*";
    private static final Pattern EXERCISE =
            Pattern.compile("[a-z][a-z0-9-]*/[0-9]{2}-[a-z0-9-]+/exercise-[1-9][0-9]*");
    private static final int CONNECT_MILLIS = 300;

    private ScaffoldRunner() {
    }

    /**
     * One scaffold per exercise of the lessons: a method with {@code @GradedAgainstBugs}, no "of", and an exercise
     * item in {@code @Lesson}.
     */
    static List<Scaffold> lessonScaffolds() {
        TestPlan plan = launcher().discover(request().selectors(selectPackage("academy.restassured"))
                .filters(includeClassNamePatterns(LESSON_CLASSES)).build());
        Map<String, Scaffold> scaffolds = new TreeMap<>();
        for (TestIdentifier root : plan.getRoots()) {
            for (TestIdentifier node : plan.getDescendants(root)) {
                node.getSource().filter(MethodSource.class::isInstance).map(MethodSource.class::cast)
                        .map(MethodSource::getJavaMethod).filter(ScaffoldRunner::isScaffold)
                        .ifPresent(method -> scaffolds.putIfAbsent(method.getAnnotation(Lesson.class).value(),
                                Scaffold.of(method)));
            }
        }
        return List.copyOf(scaffolds.values());
    }

    /** Runs the scaffold and sorts every run of it; one run that is not GUIDING decides. */
    static Outcome run(Scaffold scaffold) {
        Recorder recorder = new Recorder();
        launcher().execute(request().selectors(scaffold.selector()).build(), recorder);
        if (recorder.finished.isEmpty()) {
            return Outcome.NOT_FOUND;
        }
        return recorder.finished.stream().map(ended -> outcomeOf(ended, scaffold))
                .filter(outcome -> outcome != Outcome.GUIDING)
                .findFirst().orElse(Outcome.GUIDING);
    }

    // A list safe for other threads, because JUnit may report a test from the thread that ran it.
    private static final class Recorder implements TestExecutionListener {

        private final List<TestExecutionResult> finished = new CopyOnWriteArrayList<>();

        @Override
        public void executionFinished(TestIdentifier node, TestExecutionResult ended) {
            if (node.isTest()) {
                finished.add(ended);
            }
        }
    }

    /** True when something accepts a connection on the local port within a short timeout. */
    static boolean somethingAnswersOn(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", port), CONNECT_MILLIS);
            return true;
        } catch (IOException nothingAnswers) {
            // Refused or timed out: on Windows a closed local port can also time out.
            return false;
        }
    }

    /** True when the home lies under this module's target/ folder, where the build may write. */
    static boolean isUnderTarget(Path home) {
        return home.toAbsolutePath().normalize().startsWith(Path.of("target").toAbsolutePath().normalize());
    }

    private static boolean isScaffold(Method method) {
        GradedAgainstBugs graded = method.getAnnotation(GradedAgainstBugs.class);
        Lesson lesson = method.getAnnotation(Lesson.class);
        return graded != null && graded.of().isEmpty() && lesson != null && EXERCISE.matcher(lesson.value()).matches();
    }

    private static Outcome outcomeOf(TestExecutionResult ended, Scaffold scaffold) {
        if (ended.getStatus() == TestExecutionResult.Status.SUCCESSFUL || ended.getThrowable().isEmpty()) {
            return Outcome.PASSED;
        }
        Throwable thrown = ended.getThrowable().get();
        if (!(thrown instanceof AssertionError)) {
            return Outcome.SETUP_ERROR;
        }
        boolean namesExercise = String.valueOf(thrown.getMessage()).contains(scaffold.exercise());
        return raisedBy(thrown, scaffold) && namesExercise ? Outcome.GUIDING : Outcome.WRONG_MESSAGE;
    }

    private static boolean raisedBy(Throwable thrown, Scaffold scaffold) {
        // The scaffold's own fail(...) threw when the first frame outside JUnit is the scaffold method.
        return Arrays.stream(thrown.getStackTrace())
                .filter(frame -> !frame.getClassName().startsWith("org.junit.")
                        && !frame.getClassName().startsWith("org.opentest4j."))
                .findFirst()
                .filter(frame -> frame.getClassName().equals(scaffold.className())
                        && frame.getMethodName().equals(scaffold.methodName()))
                .isPresent();
    }

    private static Launcher launcher() {
        // No auto-registered listener: the academy's own listener would record each run as progress.
        return LauncherFactory.create(LauncherConfig.builder()
                .enableTestExecutionListenerAutoRegistration(false)
                .build());
    }
}
