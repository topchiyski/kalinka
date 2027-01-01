package academy.junit.grading;

import academy.core.event.Verdict;
import academy.junit.grading.BugRuns.BugRun;
import academy.junit.grading.GradingRules.Grade;
import academy.junit.grading.GradingRules.Outcome;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The learner-facing text of an errored bug and of the crashed rows of a parameterized test. */
class FeedbackTest {

    static final String ITEM = "rest-assured/01-first-request/exercise-1";
    static final PlantedBug VISIBLE = new PlantedBug("bug-x", false, Optional.empty());
    static final PlantedBug HIDDEN = new PlantedBug("bug-h", true, Optional.empty());
    static final String CRASHED = "Your test crashed instead of failing an assertion, so this does not count: ";

    /** A grading row: two spaces, the run in a column 46 wide, a space, then the outcome and its note. */
    static String row(String run, String outcomeAndNote) {
        return "  " + run + " ".repeat(46 - run.length()) + " " + outcomeAndNote;
    }

    static String erroredLine(String message) {
        Grade grade = new Grade(VISIBLE, Verdict.ERRORED, Optional.of(new IllegalStateException(message)), List.of());
        return Feedback.notCaught(ITEM, List.of(grade));
    }

    /** Row 1 catches the bug by assertion; row 2 crashes. */
    static Grade caughtWithACrashedSecondRow(PlantedBug bug) {
        return GradingRules.grade(bug, Outcome.PASSED, List.of(
                new BugRun(Outcome.ASSERTION_FAILED, Optional.of(new AssertionError("caught"))),
                new BugRun(Outcome.OTHER_FAILURE, Optional.of(new IllegalStateException("boom")))));
    }

    @Test
    void aCrashMessageOfThreeHundredCharactersIsShownWhole() {
        String message = "x".repeat(300);

        assertThat(erroredLine(message)).endsWith("IllegalStateException: " + message);
    }

    @Test
    void aLongerCrashMessageIsCutAtThreeHundredCharacters() {
        String message = "x".repeat(301);

        assertThat(erroredLine(message)).endsWith("IllegalStateException: " + "x".repeat(300) + "...");
    }

    @Test
    void aCrashMessageOnSeveralLinesIsShownOnOne() {
        assertThat(erroredLine("first\n  second")).endsWith("IllegalStateException: first second");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aCaughtBugIsFollowedByAnErroredLineForEachRowThatCrashed() {
        String block = Feedback.report(ITEM, List.of(caughtWithACrashedSecondRow(VISIBLE)));

        assertThat(block.lines()).containsExactly(
                row("bug-free Shelf", "PASS"),
                row("bug-x", "CAUGHT   caught"),
                row("bug-x row 2", "ERRORED  " + CRASHED + "IllegalStateException: boom"),
                "Lesson 01, exercise 1: 1 of 1 bug caught");
    }

    static String caughtLine(String message) {
        Grade grade = GradingRules.grade(VISIBLE, Outcome.PASSED, Outcome.ASSERTION_FAILED,
                Optional.of(new AssertionError(message)));
        return Feedback.report(ITEM, List.of(grade)).lines().filter(line -> line.contains("bug-x")).findFirst()
                .orElseThrow();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void aCaughtBugsLineShowsTheAssertionMessageOnOneLine() {
        assertThat(caughtLine("status of GET /answer\n  expected: <404> but was: <200>"))
                .isEqualTo(row("bug-x", "CAUGHT   status of GET /answer expected: <404> but was: <200>"));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void aLongCaughtMessageIsCutAtThreeHundredCharacters() {
        assertThat(caughtLine("y".repeat(301))).endsWith("CAUGHT   " + "y".repeat(300) + "...");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void theCrashedRowOfAHiddenBugShowsItsIdTheMarkAndTheCrashOnly() {
        String block = Feedback.report(ITEM, List.of(caughtWithACrashedSecondRow(VISIBLE),
                caughtWithACrashedSecondRow(HIDDEN)));

        assertThat(block.lines().filter(line -> line.contains("bug-h"))).containsExactly(
                row("bug-h", "CAUGHT   (hidden)"),
                row("bug-h row 2", "ERRORED  (hidden) " + CRASHED + "IllegalStateException: boom"));
    }

    @Test
    void theFailureMessageNamesTheBugsThatWereNotCaughtWithoutTheirCrashedRows() {
        Grade caught = caughtWithACrashedSecondRow(VISIBLE);
        Grade errored = new Grade(HIDDEN, Verdict.ERRORED, Optional.of(new IllegalStateException("bang")), List.of());

        assertThat(Feedback.notCaught(ITEM, List.of(caught, errored)).lines()).containsExactly(
                "Lesson 01, exercise 1: 1 of 2 bugs caught",
                row("bug-h", "ERRORED  (hidden) " + CRASHED + "IllegalStateException: bang"));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-21")
    void theItemIsNamedInWordsWithItsKindAndNumber() {
        assertThat(Feedback.notGraded("rest-assured/03-collections-and-pagination/bad-and-good-example-1"))
                .as("the label of a bad and good example, its key's hyphens read as spaces")
                .startsWith("Lesson 03, bad and good example 1: not graded.");
        assertThat(Feedback.notGraded("rest-assured/08-maintainable-suites-and-final-project/red-test-1"))
                .as("the label of a red test, its key's hyphen read as a space")
                .startsWith("Lesson 08, red test 1: not graded.");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-21")
    void anItemOfAnotherFormIsNamedAsItIs() {
        assertThat(Feedback.notGraded("first-request")).startsWith("first-request: not graded.");
    }
}
