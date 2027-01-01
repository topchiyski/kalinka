package academy.junit.grading;

import academy.core.event.Verdict;
import academy.junit.grading.BugRuns.BugRun;
import org.junit.platform.engine.TestExecutionResult;
import org.opentest4j.TestAbortedException;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;

/**
 * The five grading rules (GRADER-RULE-1 to GRADER-RULE-5 in the grading engine spec), with no I/O. It is the only class
 * that names a {@link Verdict} constant (TEST-CONDITION-ARCHITECTURE-11); code that prints or publishes asks a
 * {@link Grade} what it needs.
 */
final class GradingRules {

    /** How one run of a test ended. */
    enum Outcome { PASSED, ASSERTION_FAILED, OTHER_FAILURE, TIMED_OUT, ABORTED, DID_NOT_RUN }

    /**
     * The verdict for one planted bug, with what the bug run threw.
     * It also holds the crashed rows of a parameterized test that its own line does not show (GRADER-RULE-3: shown,
     * never a catch).
     */
    record Grade(PlantedBug bug, Verdict verdict, Optional<Throwable> failure, List<Row> crashedRows) {

        Grade {
            crashedRows = List.copyOf(crashedRows);
        }

        boolean caught() {
            return verdict == Verdict.CAUGHT;
        }

        boolean escaped() {
            return verdict == Verdict.ESCAPED;
        }

        boolean errored() {
            return verdict == Verdict.ERRORED;
        }

        /** GRADER-RULE-4 and GRADER-RULE-5: an escaped bug shows its hint, unless it is hidden. */
        Optional<String> visibleHint() {
            return escaped() && !bug.hidden() ? bug.hint() : Optional.empty();
        }

        /**
         * FUNCTIONAL-REQUIREMENT-46: a caught bug shows the message of the assertion that caught it, unless it is
         * hidden.
         */
        Optional<String> visibleMessage() {
            return caught() && !bug.hidden() ? failure.map(Throwable::getMessage) : Optional.empty();
        }
    }

    /** One row of a parameterized test under one bug: its number, counted from 1, and its own grade. */
    record Row(int number, Grade grade) {
    }

    private GradingRules() {
    }

    /**
     * The outcome of a run from the exception it threw: nothing is a pass, and only an
     * {@code AssertionError} or a subclass is an assertion failure (GRADER-RULE-2).
     */
    static Outcome classify(Optional<Throwable> thrown) {
        if (thrown.isEmpty()) {
            return Outcome.PASSED;
        }
        Throwable failure = thrown.get();
        if (failure instanceof TestAbortedException) {
            return Outcome.ABORTED;
        }
        if (failure instanceof AssertionError) {
            return Outcome.ASSERTION_FAILED;
        }
        if (failure instanceof TimeoutException) {
            return Outcome.TIMED_OUT;
        }
        return Outcome.OTHER_FAILURE;
    }

    /**
     * The outcome of a bug run from its test node. No node means the test did not run, for
     * example because its {@code @BeforeAll} failed. A failure without an exception is never a
     * pass.
     */
    static Outcome classifyNode(Optional<TestExecutionResult> node) {
        if (node.isEmpty()) {
            return Outcome.DID_NOT_RUN;
        }
        TestExecutionResult ended = node.get();
        return switch (ended.getStatus()) {
            case SUCCESSFUL -> Outcome.PASSED;
            case ABORTED -> Outcome.ABORTED;
            case FAILED -> ended.getThrowable().isPresent()
                    ? classify(ended.getThrowable())
                    : Outcome.OTHER_FAILURE;
        };
    }

    /** GRADER-RULE-1: a test is graded only if it passes on the bug-free Shelf. */
    static boolean graded(Outcome correctBuild) {
        return correctBuild == Outcome.PASSED;
    }

    /**
     * GRADER-RULE-1 for the rows of a parameterized test (FUNCTIONAL-REQUIREMENT-14): it passed on the bug-free
     * Shelf only when it ran and every row passed; otherwise the outcome of the first row that did not.
     */
    static Outcome correctBuild(List<Outcome> rows) {
        if (rows.isEmpty()) {
            return Outcome.DID_NOT_RUN;
        }
        return rows.stream().filter(row -> row != Outcome.PASSED).findFirst().orElse(Outcome.PASSED);
    }

    /**
     * The verdict for one planted bug over every row of the test, each graded by itself (FUNCTIONAL-REQUIREMENT-14).
     * One row that fails by assertion catches the bug; it escapes only when every row passed; any
     * other mix is ERRORED, and so is a bug run without a row. The bug's own line shows the row
     * that caught it or the first crash; every other crashed row keeps a line of its own.
     */
    static Grade grade(PlantedBug bug, Outcome correctBuild, List<BugRun> runs) {
        requireGraded(correctBuild);
        List<Row> rows = IntStream.range(0, runs.size())
                .mapToObj(index -> new Row(index + 1,
                        grade(bug, correctBuild, runs.get(index).outcome(), runs.get(index).failure())))
                .toList();
        List<Row> crashed = rows.stream().filter(row -> row.grade().errored()).toList();
        Optional<Row> catching = rows.stream().filter(row -> row.grade().caught()).findFirst();
        if (catching.isPresent()) {
            return new Grade(bug, Verdict.CAUGHT, catching.get().grade().failure(), crashed);
        }
        if (!rows.isEmpty() && rows.stream().allMatch(row -> row.grade().escaped())) {
            return new Grade(bug, Verdict.ESCAPED, Optional.empty(), List.of());
        }
        Optional<Throwable> firstCrash = crashed.stream().findFirst().flatMap(row -> row.grade().failure());
        return new Grade(bug, Verdict.ERRORED, firstCrash, crashed.stream().skip(1).toList());
    }

    /**
     * The verdict for one planted bug. GRADER-RULE-2: only an assertion failure catches it.
     * GRADER-RULE-3: a crash, a timeout, an assumption failure or a test that did not run is
     * ERRORED. GRADER-RULE-4: a pass escapes.
     */
    static Grade grade(PlantedBug bug, Outcome correctBuild, Outcome bugRun, Optional<Throwable> failure) {
        requireGraded(correctBuild);
        Verdict verdict = switch (bugRun) {
            case ASSERTION_FAILED -> Verdict.CAUGHT;
            case PASSED -> Verdict.ESCAPED;
            case OTHER_FAILURE, TIMED_OUT, ABORTED, DID_NOT_RUN -> Verdict.ERRORED;
        };
        return new Grade(bug, verdict, failure, List.of());
    }

    private static void requireGraded(Outcome correctBuild) {
        if (!graded(correctBuild)) {
            throw new IllegalArgumentException("GRADER-RULE-1: no bug is graded after a run on the bug-free Shelf"
                    + " that ended " + correctBuild);
        }
    }
}
