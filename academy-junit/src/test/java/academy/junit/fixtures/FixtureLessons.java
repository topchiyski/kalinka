package academy.junit.fixtures;

import academy.junit.Lesson;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static academy.junit.spi.BugReportKeys.entry;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Lesson classes that academy-junit's tests run through a nested Launcher. They stand in for
 * learner tests; their report entries stand in for the grading engine. Surefire never
 * picks them up (the class names do not end in Test, Tests, TestCase or Properties), and some
 * fail on purpose.
 */
public final class FixtureLessons {

    private FixtureLessons() {
    }

    /** TEST-CONDITION-GRADER-11: one exercise run with 3 bugs. */
    public static class ThreeBugs {
        @Test
        @Lesson("rest-assured/03-collections-and-pagination/exercise-1")
        void exercise(TestReporter reporter) {
            reporter.publishEntry(entry("bug-pagination-off-by-one", "CAUGHT", false, null, null));
            reporter.publishEntry(entry("bug-404-returns-200", "ESCAPED", false, "Check the status code on unknown IDs", null));
            reporter.publishEntry(entry("bug-title-null", "ERRORED", false, null, null));
        }
    }

    /** TEST-CONDITION-GRADER-12: an example test and a theory check. */
    public static class ExampleAndTheory {
        @Test
        @Lesson("rest-assured/02-response-bodies/example-1")
        void example() {
            assertEquals(4, 2 + 2);
        }

        @Test
        @Lesson("rest-assured/02-response-bodies/theory-1")
        void theoryCheck() {
            assertEquals("GET", "get".toUpperCase(java.util.Locale.ROOT));
        }
    }

    /** TEST-CONDITION-GRADER-14: 2 visible bugs and 1 hidden bug whose entry wrongly carries a hint. */
    public static class Hidden {
        @Test
        @Lesson("rest-assured/04-creating-resources/exercise-1")
        void exercise(TestReporter reporter) {
            reporter.publishEntry(entry("bug-created-returns-200", "CAUGHT", false, "Check the status of a create", null));
            reporter.publishEntry(entry("bug-location-missing", "ESCAPED", false, "Check the Location header", null));
            reporter.publishEntry(entry("bug-hidden-price", "CAUGHT", true, "SECRET HIDDEN HINT", null));
        }
    }

    /** A plain test without @Lesson. */
    public static class NotALesson {
        @Test
        void plain(TestReporter reporter) {
            reporter.publishEntry(entry("bug-x", "CAUGHT", false, null, null));
        }
    }

    /** A parameterized lesson whose second row fails. */
    public static class ParameterizedOneFailingRow {
        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3})
        @Lesson("rest-assured/03-collections-and-pagination/exercise-2")
        void rows(int row) {
            assertEquals(0, row == 2 ? 1 : 0, "row " + row);
        }
    }

    /**
     * A graded run that passed against the bug-free Shelf and let one bug escape: the engine
     * publishes the verdicts, then fails the node.
     */
    public static class GradedOneEscaped {
        @Test
        @Lesson("rest-assured/03-collections-and-pagination/exercise-4")
        void exercise(TestReporter reporter) {
            reporter.publishEntry(entry("bug-caught", "CAUGHT", false, null, null));
            reporter.publishEntry(entry("bug-escaped", "ESCAPED", false, "Check the body", null));
            throw new AssertionError("Lesson 03, exercise 4: 1 of 2 bugs caught");
        }
    }

    /** A parameterized lesson whose rows all pass. */
    public static class ParameterizedAllPass {
        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3})
        @Lesson("rest-assured/03-collections-and-pagination/exercise-3")
        void rows(int row) {
            assertEquals(row, row);
        }
    }

    /** A parameterized lesson whose rows all pass and whose verdicts are published after its last row. */
    public static class ParameterizedGradedAfterTheLastRow {
        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3})
        @Lesson("rest-assured/03-collections-and-pagination/exercise-5")
        @ExtendWith(VerdictsAfterTheLastRow.class)
        void rows(int row) {
            assertEquals(row, row);
        }
    }

    /** A parameterized lesson whose second row fails, with verdicts published on it after its last row. */
    public static class ParameterizedFailingRowWithVerdicts {
        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3})
        @Lesson("rest-assured/03-collections-and-pagination/exercise-6")
        @ExtendWith(VerdictsAfterTheLastRow.class)
        void rows(int row) {
            assertEquals(0, row == 2 ? 1 : 0, "row " + row);
        }
    }

    /** A parameterized lesson whose second row is aborted, with verdicts published on it after its last row. */
    public static class ParameterizedAbortedRowWithVerdicts {
        @ParameterizedTest
        @ValueSource(ints = {1, 2})
        @Lesson("rest-assured/03-collections-and-pagination/exercise-7")
        @ExtendWith(VerdictsAfterTheLastRow.class)
        void rows(int row) {
            Assumptions.assumeTrue(row == 1, "row " + row + " needs the server");
        }
    }

    /** A parameterized lesson whose first row publishes a bug entry of its own. */
    public static class ParameterizedRowReportsABug {
        @ParameterizedTest
        @ValueSource(ints = {1, 2})
        @Lesson("rest-assured/03-collections-and-pagination/exercise-8")
        void rows(int row, TestReporter reporter) {
            if (row == 1) {
                reporter.publishEntry(entry("bug-from-a-row", "CAUGHT", false, null, null));
            }
        }
    }

    public static class Skipped {
        @Test
        @Disabled("fixture: skipped on purpose")
        @Lesson("rest-assured/01-first-request/exercise-1")
        void skipped() {
        }
    }

    public static class FailingAndAborted {
        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        void failing() {
            assertEquals(200, 404);
        }

        @Test
        @Lesson("rest-assured/01-first-request/example-1")
        void aborted() {
            Assumptions.assumeTrue(false, "server is down");
        }
    }

    /** A hidden bug with a hint (the one repair, no ID). */
    public static class HiddenHint {
        @Test
        @Lesson("rest-assured/05-negative-and-boundary-tests/exercise-1")
        void exercise(TestReporter reporter) {
            reporter.publishEntry(entry("bug-hidden", "ESCAPED", true, "must not be recorded", null));
        }
    }

    /** A caught visible bug with its message, and a hidden one whose entry wrongly carries one. */
    public static class CaughtMessages {
        @Test
        @Lesson("rest-assured/05-negative-and-boundary-tests/exercise-2")
        void exercise(TestReporter reporter) {
            reporter.publishEntry(entry("bug-visible", "CAUGHT", false, null, "expected: <404> but was: <200>"));
            reporter.publishEntry(entry("bug-hidden", "CAUGHT", true, null, "SECRET HIDDEN MESSAGE"));
        }
    }

    public static class RepeatedBug {
        @Test
        @Lesson("rest-assured/05-negative-and-boundary-tests/exercise-1")
        void exercise(TestReporter reporter) {
            reporter.publishEntry(entry("bug-twice", "CAUGHT", false, null, null));
            reporter.publishEntry(entry("bug-twice", "ESCAPED", false, "second entry", null));
        }
    }

    /** A bug with an unknown verdict next to a good one. */
    public static class UnknownVerdict {
        @Test
        @Lesson("rest-assured/05-negative-and-boundary-tests/exercise-1")
        void exercise(TestReporter reporter) {
            reporter.publishEntry(entry("bug-good", "CAUGHT", false, null, null));
            reporter.publishEntry(entry("bug-odd", "MAYBE", false, null, null));
        }
    }

    /** Five passing lessons, for notify counts. */
    public static class FiveLessons {
        @Test
        @Lesson("rest-assured/06-updates-deletes-and-isolation/example-1")
        void one() {
        }

        @Test
        @Lesson("rest-assured/06-updates-deletes-and-isolation/example-2")
        void two() {
        }

        @Test
        @Lesson("rest-assured/06-updates-deletes-and-isolation/exercise-1")
        void three() {
        }

        @Test
        @Lesson("rest-assured/06-updates-deletes-and-isolation/solution-1")
        void four() {
        }

        @Test
        @Lesson("rest-assured/06-updates-deletes-and-isolation/takeaway-1")
        void five() {
        }
    }

    /** TEST-CONDITION-GRADER-16: one lesson test per newer item type: real incident, prediction, red test. */
    public static class NewerItemTypes {
        @Test
        @Lesson("rest-assured/01-first-request/real-incident-1")
        void realIncident() {
        }

        @Test
        @Lesson("rest-assured/01-first-request/prediction-1")
        void prediction() {
        }

        @Test
        @Lesson("rest-assured/01-first-request/red-test-1")
        void redTest() {
        }
    }

    /** A malformed item ID; {@link #bodyRan} shows whether the test body ran. */
    public static class MalformedId {
        public static volatile boolean bodyRan;

        @Test
        @Lesson("rest-assured/3/example")
        void exercise() {
            bodyRan = true;
        }
    }
}
