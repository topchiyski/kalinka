package academy.junit;

import academy.core.event.Envelope;
import academy.core.event.ErrorInfo;
import academy.core.event.Event;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.core.home.AcademyHomeResolver;
import academy.core.log.AppendResult;
import academy.core.log.EventLog;
import academy.junit.spi.ShelfAddress;
import academy.junit.spi.BugReportKeys;
import org.junit.platform.commons.support.AnnotationSupport;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Records one {@code test.finished} event per lesson test and tells the server.
 * Recording follows FUNCTIONAL-REQUIREMENT-2 and technical design 6.3, telling the server follows
 * NON-FUNCTIONAL-REQUIREMENT-2, and it never changes a test result: every exception inside it becomes one warning.
 */
public final class AcademyListener implements TestExecutionListener {

    private static final String SOURCE = "ide";
    static final String SESSION = UUID.randomUUID().toString();
    private static final Duration DRAIN = Duration.ofSeconds(1);

    private static final Consumer<String> SYSTEM_WARNINGS = message ->
            System.getLogger("academy.junit").log(System.Logger.Level.WARNING, message);

    private final Supplier<EventLog> log;
    private final Notifier notifier;
    private final Clock clock;
    private final Consumer<String> warnings;
    private final ConcurrentMap<UniqueId, Run> runs = new ConcurrentHashMap<>();

    /** The listener the JUnit Platform loads: the JVM's academy home, the configured server. */
    public AcademyListener() {
        this(JvmDefaults::eventLog, JvmDefaults.notifier(), Clock.systemUTC(), SYSTEM_WARNINGS);
    }

    /** For tests: a fixed log, notifier, clock and warning sink. */
    AcademyListener(EventLog log, Notifier notifier, Clock clock, Consumer<String> warnings) {
        this(() -> log, notifier, clock, warnings);
    }

    private AcademyListener(Supplier<EventLog> log, Notifier notifier, Clock clock, Consumer<String> warnings) {
        this.log = Objects.requireNonNull(log, "log");
        this.notifier = Objects.requireNonNull(notifier, "notifier");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.warnings = Objects.requireNonNull(warnings, "warnings");
    }

    @Override
    public void executionStarted(TestIdentifier node) {
        guarded(() -> {
            // The lesson node is the outermost started node whose method carries @Lesson, so the
            // invocations of a @ParameterizedTest fold into their container.
            Optional<Lesson> lesson = lessonOf(node);
            if (lesson.isEmpty() || owner(node.getUniqueIdObject()).isPresent()) {
                return;
            }
            String item = lesson.get().value();
            boolean valid = LessonId.isValid(item);
            if (!valid) {
                warnings.accept("Kalinka: " + LessonId.problem(item) + " No result is recorded for "
                        + node.getDisplayName() + ".");
            }
            runs.put(node.getUniqueIdObject(), new Run(item, valid, clock.instant()));
        });
    }

    @Override
    public void reportingEntryPublished(TestIdentifier node, ReportEntry entry) {
        guarded(() -> {
            Run own = runs.get(node.getUniqueIdObject());
            if (own != null) {
                own.add(entry);
                return;
            }
            Optional<Run> owner = owner(node.getUniqueIdObject());
            String bug = entry.getKeyValuePairs().get(BugReportKeys.ID);
            if (owner.isPresent() && bug != null) {
                // The engine grades an exercise once, on its own node; a row never holds a verdict.
                warnings.accept("Kalinka: lesson " + owner.get().item + " reported bug " + bug
                        + " from one of its rows; entry dropped.");
            }
        });
    }

    @Override
    public void executionFinished(TestIdentifier node, TestExecutionResult outcome) {
        guarded(() -> {
            Run own = runs.remove(node.getUniqueIdObject());
            if (own != null) {
                finish(own, outcome);
                return;
            }
            owner(node.getUniqueIdObject()).ifPresent(owner -> owner.descendantFinished(outcome));
        });
    }

    @Override
    public void testPlanExecutionFinished(TestPlan testPlan) {
        guarded(() -> {
            runs.clear();
            notifier.awaitInFlight(DRAIN);
            // The in-process Shelf ends with the run, so no server thread outlives the tests.
            ShelfAddress.endOfRun();
        });
    }

    private void finish(Run run, TestExecutionResult outcome) {
        if (!run.valid) {
            return;
        }
        Instant finished = clock.instant();
        TestFinished event = run.toEvent(outcome, finished, warnings);
        if (log.get().append(event) == AppendResult.WRITTEN) {
            notifier.notify(event.id());
        }
    }

    private Optional<Run> owner(UniqueId id) {
        UniqueId current = id;
        while (true) {
            Run run = runs.get(current);
            if (run != null) {
                return Optional.of(run);
            }
            if (current.getSegments().size() <= 1) {
                return Optional.empty();
            }
            current = current.removeLastSegment();
        }
    }

    private static Optional<Lesson> lessonOf(TestIdentifier node) {
        Optional<MethodSource> source = node.getSource()
                .filter(MethodSource.class::isInstance)
                .map(MethodSource.class::cast);
        return AnnotationSupport.findAnnotation(source.map(MethodSource::getJavaMethod), Lesson.class);
    }

    private void guarded(Runnable action) {
        try {
            action.run();
        } catch (VirtualMachineError fatal) {
            throw fatal;
        } catch (Throwable failure) { // the listener boundary: nothing inside it may change a test result
            warnings.accept("Kalinka could not record a test result (" + failure
                    + "). Your test result is not affected.");
        }
    }

    // What one lesson node collected while it ran.
    private static final class Run {

        private final String item;
        private final boolean valid;
        private final Instant started;
        private final List<Map<String, String>> entries = new ArrayList<>();
        private boolean descendantFailed;
        private boolean descendantAborted;
        private Throwable firstFailure;
        private Throwable firstAbort;

        Run(String item, boolean valid, Instant started) {
            this.item = item;
            this.valid = valid;
            this.started = started;
        }

        synchronized void add(ReportEntry entry) {
            entries.add(entry.getKeyValuePairs());
        }

        synchronized void descendantFinished(TestExecutionResult outcome) {
            switch (outcome.getStatus()) {
                case FAILED -> {
                    descendantFailed = true;
                    if (firstFailure == null) {
                        firstFailure = outcome.getThrowable().orElse(null);
                    }
                }
                case ABORTED -> {
                    descendantAborted = true;
                    if (firstAbort == null) {
                        firstAbort = outcome.getThrowable().orElse(null);
                    }
                }
                case SUCCESSFUL -> {
                    // nothing to fold in
                }
            }
        }

        synchronized TestFinished toEvent(TestExecutionResult outcome, Instant finished, Consumer<String> warnings) {
            List<BugResult> bugs = gradedBugs(warnings);
            String status = status(outcome.getStatus());
            ErrorInfo error = status.equals("PASSED") ? null : new ErrorInfo(describe(cause(outcome), status));
            long durationMs = Math.max(0, Duration.between(started, finished).toMillis());
            Envelope envelope = new Envelope(Event.VERSION, Event.newId(), finished, SOURCE, SESSION);
            return new TestFinished(envelope, item, status, durationMs, bugs, error);
        }

        private List<BugResult> gradedBugs(Consumer<String> warnings) {
            List<BugResult> bugs = checkedBugs(warnings);
            if (!bugs.isEmpty() && (descendantFailed || descendantAborted)) {
                warnings.accept("Kalinka: lesson " + item + " reported verdicts, but one of its rows did not pass"
                        + " against the bug-free Shelf; verdicts dropped (GRADER-RULE-1).");
                return List.of();
            }
            return bugs;
        }

        private String status(TestExecutionResult.Status own) {
            // The status is the result the IDE shows: a graded run where a bug escaped is FAILED
            // and keeps its verdicts.
            if (failed(own)) {
                return "FAILED";
            }
            if (aborted(own)) {
                return "ABORTED";
            }
            return "PASSED";
        }

        private Optional<Throwable> cause(TestExecutionResult outcome) {
            Throwable first = failed(outcome.getStatus()) ? firstFailure : firstAbort;
            return Optional.ofNullable(first).or(outcome::getThrowable);
        }

        private boolean failed(TestExecutionResult.Status own) {
            return descendantFailed || own == TestExecutionResult.Status.FAILED;
        }

        private boolean aborted(TestExecutionResult.Status own) {
            return descendantAborted || own == TestExecutionResult.Status.ABORTED;
        }

        private List<BugResult> checkedBugs(Consumer<String> warnings) {
            List<BugResult> bugs = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Map<String, String> entry : entries) {
                String id = entry.get(BugReportKeys.ID);
                if (id == null) {
                    continue;
                }
                if (id.isBlank()) {
                    warnings.accept("Kalinka: lesson " + item + " reported a bug without an ID; entry dropped.");
                    continue;
                }
                Optional<Verdict> verdict = verdict(entry.get(BugReportKeys.VERDICT));
                if (verdict.isEmpty()) {
                    warnings.accept("Kalinka: lesson " + item + " reported bug " + id + " with unknown verdict \""
                            + entry.get(BugReportKeys.VERDICT) + "\"; entry dropped.");
                    continue;
                }
                String hiddenText = entry.get(BugReportKeys.HIDDEN);
                if (!"true".equals(hiddenText) && !"false".equals(hiddenText)) {
                    warnings.accept("Kalinka: lesson " + item + " reported bug " + id + " with hidden \""
                            + hiddenText + "\" (expected true or false); entry dropped.");
                    continue;
                }
                if (!seen.add(id)) {
                    warnings.accept("Kalinka: lesson " + item + " reported bug " + id
                            + " more than once; kept the first entry.");
                    continue;
                }
                boolean hidden = Boolean.parseBoolean(hiddenText);
                String hint = entry.get(BugReportKeys.HINT);
                if (hidden && hint != null) {
                    warnings.accept("Kalinka: lesson " + item + " reported a hint for hidden bug " + id
                            + "; the hint is dropped (GRADER-RULE-5).");
                    hint = null;
                }
                String failure = entry.get(BugReportKeys.FAILURE);
                if (hidden && failure != null) {
                    warnings.accept("Kalinka: lesson " + item + " reported a failure message for hidden bug "
                            + id + "; the message is dropped (FUNCTIONAL-REQUIREMENT-46).");
                    failure = null;
                }
                bugs.add(new BugResult(id, verdict.get(), hidden, hint, failure));
            }
            return bugs;
        }

        private static Optional<Verdict> verdict(String text) {
            return Arrays.stream(Verdict.values()).filter(verdict -> verdict.name().equals(text)).findFirst();
        }

        private static String describe(Optional<Throwable> cause, String status) {
            return cause.map(Run::summary).orElse(status + " without an exception");
        }

        private static String summary(Throwable cause) {
            String name = cause.getClass().getSimpleName().isEmpty() ? cause.getClass().getName()
                    : cause.getClass().getSimpleName();
            return cause.getMessage() == null ? name : name + ": " + cause.getMessage();
        }
    }

    // The JVM-wide defaults: the academy home is resolved once.
    private static final class JvmDefaults {

        private static final Object LOCK = new Object();
        private static volatile EventLog eventLog;
        private static volatile HttpNotifier notifier;

        private JvmDefaults() {
        }

        static EventLog eventLog() {
            EventLog log = eventLog;
            if (log == null) {
                synchronized (LOCK) {
                    log = eventLog;
                    if (log == null) {
                        log = new EventLog(AcademyHomeResolver.fromRuntime().resolve().path());
                        eventLog = log;
                    }
                }
            }
            return log;
        }

        static Notifier notifier() {
            HttpNotifier shared = notifier;
            if (shared == null) {
                synchronized (LOCK) {
                    shared = notifier;
                    if (shared == null) {
                        shared = HttpNotifier.forThisJvm(SYSTEM_WARNINGS);
                        notifier = shared;
                    }
                }
            }
            return shared;
        }
    }
}
