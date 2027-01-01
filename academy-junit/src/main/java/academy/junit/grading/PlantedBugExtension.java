package academy.junit.grading;

import academy.core.console.LearnerConsole;
import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import academy.junit.grading.BugRuns.BugRun;
import academy.junit.grading.GradingRules.Grade;
import academy.junit.grading.GradingRules.Outcome;
import academy.junit.spi.BugReportKeys;
import academy.junit.spi.ServerUrl;
import academy.junit.spi.ShelfAddress;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;
import org.junit.platform.commons.support.ReflectionSupport;
import org.junit.platform.engine.UniqueId;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import static org.junit.platform.commons.support.AnnotationSupport.findAnnotation;
import static org.junit.platform.commons.support.AnnotationSupport.isAnnotated;

/**
 * Runs a {@link GradedAgainstBugs} test once per planted bug and grades each bug run.
 * The bug runs start only after the test passes against the bug-free Shelf (technical design 6.6,
 * GRADER-RULE-1 to GRADER-RULE-5), and a parameterized test is graded once, over all its rows
 * (FUNCTIONAL-REQUIREMENT-14); the test is green only when every bug is caught, and a crash, a timeout or the engine's
 * own trouble is never a catch.
 */
public final class PlantedBugExtension implements BeforeEachCallback, AfterEachCallback {

    private static final Namespace NAMESPACE = Namespace.create(PlantedBugExtension.class);
    private static final String EXERCISE = "exercise";
    // By name: the engine compiles against junit-jupiter-api only, which does not hold this annotation.
    private static final String PARAMETERIZED_TEST = "org.junit.jupiter.params.ParameterizedTest";
    private static final Map<ServerUrl, HttpTarget> TARGETS = new ConcurrentHashMap<>();
    private static final Logger LOG = System.getLogger(PlantedBugExtension.class.getName());

    // A graded test that passed its checks.
    // It holds its own item, the bugs that grade it, their target, and whether it is the bad half of a pair.
    private record Exercise(String item, List<PlantedBug> bugs, BugTarget target, boolean badExample) {

        /**
         * FUNCTIONAL-REQUIREMENT-16: the bad half of a pair says so before its grading, since its escapes are the
         * lesson.
         */
        String labeled(String grading) {
            return badExample ? Feedback.badExample(grading) : grading;
        }
    }

    // The rows of a parameterized exercise on the bug-free Shelf. JUnit closes it with the
    // parameterized test's store, after the last row, and it then grades the exercise once, on the
    // parameterized test's own node.
    private static final class Rows implements AutoCloseable {

        private final ExtensionContext template;
        private final List<Optional<Throwable>> thrown = new CopyOnWriteArrayList<>();
        private Exercise exercise;

        Rows(ExtensionContext template) {
            this.template = template;
        }

        /** The exercise, which the first row that gets this far looks up. */
        synchronized Exercise exercise(Supplier<Exercise> lookUp) {
            if (exercise == null) {
                exercise = lookUp.get();
            }
            return exercise;
        }

        void finished(Optional<Throwable> row) {
            thrown.add(row);
        }

        @Override
        public synchronized void close() {
            // As for a plain test whose setup crashed: each row already failed with the error that
            // stopped the exercise's lookup, or with Kalinka's own trouble and what to do, so there
            // is nothing to grade.
            if (exercise == null || troubled()) {
                return;
            }
            List<Outcome> rows = thrown.stream().map(GradingRules::classify).toList();
            finish(template, exercise, GradingRules.correctBuild(rows));
        }

        private boolean troubled() {
            return thrown.stream().flatMap(Optional::stream).anyMatch(ShelfTrouble.class::isInstance);
        }
    }

    /**
     * FUNCTIONAL-REQUIREMENT-15: a reset before every run of the test, before the learner's own {@code @BeforeEach}.
     */
    @Override
    public void beforeEach(ExtensionContext context) {
        if (BugRuns.isBugRun(context)) {
            target().reset();
            return;
        }
        Method method = context.getRequiredTestMethod();
        String item = itemOf(method);
        if (isParameterized(method)) {
            ExtensionContext template = context.getParent().orElseThrow();
            Rows rows = template.getStore(NAMESPACE).computeIfAbsent(EXERCISE, key -> new Rows(template), Rows.class);
            rows.exercise(() -> exerciseOf(method, item)).target().reset();
            return;
        }
        Exercise exercise = exerciseOf(method, item);
        exercise.target().reset();
        context.getStore(NAMESPACE).put(EXERCISE, exercise);
    }

    /** Runs after the learner's own {@code @AfterEach} methods, so it sees the whole run on the bug-free Shelf. */
    @Override
    public void afterEach(ExtensionContext context) {
        if (BugRuns.isBugRun(context)) {
            return;
        }
        if (isParameterized(context.getRequiredTestMethod())) {
            rowsOf(context).ifPresent(rows -> rows.finished(context.getExecutionException()));
            return;
        }
        Exercise exercise = context.getStore(NAMESPACE).remove(EXERCISE, Exercise.class);
        if (exercise == null) {
            return;
        }
        finish(context, exercise, GradingRules.classify(context.getExecutionException()));
    }

    private static void finish(ExtensionContext node, Exercise exercise, Outcome correctBuild) {
        if (GradingRules.graded(correctBuild)) {
            grade(node, exercise, correctBuild);
        } else {
            leaveUngraded(exercise);
        }
    }

    private static void leaveUngraded(Exercise exercise) {
        exercise.target().reset();
        LearnerConsole.show(Feedback.notGraded(exercise.item()));
    }

    private static void grade(ExtensionContext node, Exercise exercise, Outcome correctBuild) {
        long started = System.nanoTime();
        List<Grade> grades = gradeEachBug(UniqueId.parse(node.getUniqueId()), exercise, correctBuild);
        exercise.target().reset();
        logGrading(exercise.item(), grades, Duration.ofNanos(System.nanoTime() - started));
        report(node, exercise, grades);
    }

    // At debug level, so the learner's console never shows it; the server's log file gets it when the server runs
    // the grading.
    private static void logGrading(String item, List<Grade> grades, Duration took) {
        long caught = grades.stream().filter(Grade::caught).count();
        long errored = grades.stream().filter(Grade::errored).count();
        long escaped = grades.size() - caught - errored;
        // "number,#" keeps the milliseconds as plain digits: the default number format groups them (1,234).
        LOG.log(Level.DEBUG, "graded {0}: {1} caught, {2} escaped, {3} errored in {4,number,#} ms", item, caught,
                escaped, errored, took.toMillis());
    }

    private static void report(ExtensionContext node, Exercise exercise, List<Grade> grades) {
        LearnerConsole.show(exercise.labeled(Feedback.report(exercise.item(), grades)));
        grades.forEach(grade -> node.publishReportEntry(BugReportKeys.entry(grade.bug().id(),
                grade.verdict().name(), grade.bug().hidden(), grade.visibleHint().orElse(null),
                grade.visibleMessage().orElse(null))));
        if (!grades.stream().allMatch(Grade::caught)) {
            throw new BugsNotCaught(exercise.labeled(Feedback.notCaught(exercise.item(), grades)));
        }
    }

    private static List<Grade> gradeEachBug(UniqueId test, Exercise exercise, Outcome correctBuild) {
        BugRuns runs = new BugRuns(exercise.target(), BugRuns.TIME_LIMIT);
        List<Grade> grades = new ArrayList<>();
        for (PlantedBug bug : exercise.bugs()) {
            List<BugRun> rows = runs.run(test, bug);
            grades.add(GradingRules.grade(bug, correctBuild, rows));
        }
        return List.copyOf(grades);
    }

    private static Exercise exerciseOf(Method method, String item) {
        String bugSource = bugSourceOf(method, item);
        BugTarget target = target();
        List<PlantedBug> bugs = target.bugsOf(bugSource);
        if (bugs.isEmpty()) {
            throw new ShelfTrouble(Feedback.noBugs(bugSource));
        }
        return new Exercise(item, bugs, target, isAnnotated(method, BadExample.class));
    }

    private static Optional<Rows> rowsOf(ExtensionContext row) {
        return row.getParent().map(template -> template.getStore(NAMESPACE).get(EXERCISE, Rows.class));
    }

    private static String itemOf(Method method) {
        // A graded test is a plain @Test or a @ParameterizedTest with @Lesson; anything else is
        // refused before its body runs.
        Optional<Lesson> lesson = findAnnotation(method, Lesson.class);
        if (lesson.isEmpty()) {
            throw new ExtensionConfigurationException(Feedback.withoutLesson());
        }
        if (isAnnotated(method, RepeatedTest.class)) {
            throw new ExtensionConfigurationException(Feedback.repeated());
        }
        if (isAnnotated(method, TestTemplate.class) && !isParameterized(method)) {
            throw new ExtensionConfigurationException(Feedback.templateNotSupportedYet());
        }
        if (isAnnotated(method, TestFactory.class)) {
            throw new ExtensionConfigurationException(Feedback.factoryNotSupportedYet());
        }
        return lesson.get().value();
    }

    private static boolean isParameterized(Method method) {
        return ReflectionSupport.tryToLoadClass(PARAMETERIZED_TEST, method.getDeclaringClass().getClassLoader())
                .toOptional()
                .map(type -> type.asSubclass(Annotation.class))
                .filter(type -> isAnnotated(method, type))
                .isPresent();
    }

    private static String bugSourceOf(Method method, String item) {
        // FUNCTIONAL-REQUIREMENT-42: only the bugs are borrowed. The runs stay under the test's own item, so the
        // lender's status never changes.
        String borrowed = findAnnotation(method, GradedAgainstBugs.class).map(GradedAgainstBugs::of).orElse("");
        return borrowed.isEmpty() ? item : borrowed;
    }

    private static BugTarget target() {
        return TARGETS.computeIfAbsent(ShelfAddress.resolved(), HttpTarget::new);
    }
}
