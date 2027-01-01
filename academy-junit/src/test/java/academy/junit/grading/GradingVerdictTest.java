package academy.junit.grading;

import academy.core.event.Verdict;
import academy.junit.grading.BugRuns.BugRun;
import academy.junit.grading.GradingRules.Grade;
import academy.junit.grading.GradingRules.Outcome;
import academy.junit.grading.GradingRules.Row;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestExecutionResult;
import org.opentest4j.AssertionFailedError;
import org.opentest4j.MultipleFailuresError;
import org.opentest4j.TestAbortedException;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** The verdict decision table of the grading engine spec, one row per test, on GradingRules alone. */
class GradingVerdictTest {

    static final PlantedBug VISIBLE = new PlantedBug("bug-visible", false, Optional.of("Check the status code"));
    static final PlantedBug HIDDEN = new PlantedBug("bug-hidden", true, Optional.empty());

    static Grade underABug(Throwable thrown) {
        return GradingRules.grade(VISIBLE, Outcome.PASSED, GradingRules.classify(Optional.of(thrown)), Optional.of(thrown));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-01")
    void anAssertionErrorUnderABugIsACatch() {
        Grade grade = underABug(new AssertionFailedError("expected: <404> but was: <200>"));

        assertThat(grade.verdict()).isEqualTo(Verdict.CAUGHT);
        assertThat(grade.caught()).as("the grade counts as caught").isTrue();
        assertThat(grade.visibleHint()).as("a caught bug shows no hint").isEmpty();
    }

    @Test
    void everyAssertionErrorSubclassIsACatch() {
        List<Throwable> assertionErrors = List.of(new AssertionError("plain"),
                new MultipleFailuresError("grouped", List.of(new AssertionError("one"))));

        assertThat(assertionErrors).map(GradingVerdictTest::underABug).map(Grade::verdict)
                .containsOnly(Verdict.CAUGHT);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-02")
    void aPassUnderABugEscapesAndShowsTheHint() {
        Grade grade = GradingRules.grade(VISIBLE, Outcome.PASSED, Outcome.PASSED, Optional.empty());

        assertThat(grade.verdict()).isEqualTo(Verdict.ESCAPED);
        assertThat(grade.escaped()).as("the grade counts as escaped").isTrue();
        assertThat(grade.visibleHint()).contains("Check the status code");
    }

    @Test
    void aHiddenBugThatEscapesShowsNoHint() {
        Grade grade = GradingRules.grade(HIDDEN, Outcome.PASSED, Outcome.PASSED, Optional.empty());

        assertThat(grade.verdict()).isEqualTo(Verdict.ESCAPED);
        assertThat(grade.visibleHint()).isEmpty();
    }

    @Test
    void aHiddenBugCannotCarryAHint() {
        assertThatThrownBy(() -> new PlantedBug("bug-hidden", true, Optional.of("secret")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GRADER-RULE-5");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void aFailingCorrectBuildIsNotGradedAndNoBugIsGraded() {
        Outcome correctBuild = GradingRules.classify(Optional.of(new AssertionFailedError("on the bug-free Shelf")));

        assertThat(GradingRules.graded(correctBuild)).as("graded after a failing run on the bug-free Shelf")
                .isFalse();
        assertThatThrownBy(() -> GradingRules.grade(VISIBLE, correctBuild, Outcome.ASSERTION_FAILED, Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GRADER-RULE-1");
    }

    @Test
    void onlyAPassingCorrectBuildIsGraded() {
        assertThat(Outcome.values())
                .filteredOn(GradingRules::graded)
                .containsExactly(Outcome.PASSED);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-04")
    void aCrashUnderABugIsNotACatch() {
        Grade grade = underABug(new NullPointerException("in test code"));

        assertThat(grade.verdict()).isEqualTo(Verdict.ERRORED);
        assertThat(grade.errored()).as("the grade counts as errored").isTrue();
        assertThat(grade.caught()).as("the grade counts as caught").isFalse();
        assertThat(grade.visibleHint()).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-05")
    void aTimeoutUnderABugIsNotACatch() {
        TimeoutException timeout = new TimeoutException("exercise() timed out after 10 seconds");
        timeout.initCause(new AssertionError("an assertion inside the timed out run"));

        assertThat(GradingRules.classify(Optional.of(timeout))).isEqualTo(Outcome.TIMED_OUT);
        assertThat(underABug(timeout).verdict()).isEqualTo(Verdict.ERRORED);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-06")
    void anAssumptionFailureUnderABugIsNotACatch() {
        TestAbortedException aborted = new TestAbortedException("Assumption failed");

        assertThat(GradingRules.classify(Optional.of(aborted))).isEqualTo(Outcome.ABORTED);
        assertThat(underABug(aborted).verdict()).isEqualTo(Verdict.ERRORED);
    }

    @Test
    void aBugRunWhoseTestDidNotRunIsErrored() {
        Outcome bugRun = GradingRules.classifyNode(Optional.empty());

        assertThat(bugRun).isEqualTo(Outcome.DID_NOT_RUN);
        assertThat(GradingRules.grade(VISIBLE, Outcome.PASSED, bugRun, Optional.empty()).verdict())
                .isEqualTo(Verdict.ERRORED);
    }

    @Test
    void aTestNodeIsClassifiedByItsStatusAndException() {
        assertThat(GradingRules.classifyNode(Optional.of(TestExecutionResult.successful()))).isEqualTo(Outcome.PASSED);
        assertThat(GradingRules.classifyNode(Optional.of(TestExecutionResult.aborted(new TestAbortedException()))))
                .isEqualTo(Outcome.ABORTED);
        assertThat(GradingRules.classifyNode(Optional.of(TestExecutionResult.failed(new AssertionError()))))
                .isEqualTo(Outcome.ASSERTION_FAILED);
        assertThat(GradingRules.classifyNode(Optional.of(TestExecutionResult.failed(new IllegalStateException()))))
                .isEqualTo(Outcome.OTHER_FAILURE);
    }

    @Test
    void aFailedNodeWithoutAnExceptionIsNeverAPass() {
        assertThat(GradingRules.classifyNode(Optional.of(TestExecutionResult.failed(null))))
                .isEqualTo(Outcome.OTHER_FAILURE);
    }

    @Test
    void nothingThrownIsAPass() {
        assertThat(GradingRules.classify(Optional.empty())).isEqualTo(Outcome.PASSED);
    }

    static final BugRun PASSING_ROW = new BugRun(Outcome.PASSED, Optional.empty());

    static BugRun row(Outcome outcome, Throwable thrown) {
        return new BugRun(outcome, Optional.of(thrown));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void oneRowThatFailsByAssertionCatchesTheBugNextToAPassingAndACrashingRow() {
        AssertionError catching = new AssertionError("expected: <404> but was: <200>");
        IllegalStateException crash = new IllegalStateException("row 3 crashed");

        Grade grade = GradingRules.grade(VISIBLE, Outcome.PASSED,
                List.of(PASSING_ROW, row(Outcome.ASSERTION_FAILED, catching), row(Outcome.OTHER_FAILURE, crash)));

        assertThat(grade.verdict()).isEqualTo(Verdict.CAUGHT);
        assertThat(grade.failure()).as("the failure of the row that caught the bug").containsSame(catching);
        assertThat(grade.crashedRows()).as("the crashed rows, each with its own line")
                .extracting(Row::number, row -> row.grade().verdict(), row -> row.grade().failure().orElseThrow())
                .containsExactly(tuple(3, Verdict.ERRORED, crash));
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void aBugEscapesOnlyWhenEveryRowPassed() {
        Grade grade = GradingRules.grade(VISIBLE, Outcome.PASSED, List.of(PASSING_ROW, PASSING_ROW));

        assertThat(grade.verdict()).isEqualTo(Verdict.ESCAPED);
        assertThat(grade.visibleHint()).contains("Check the status code");
        assertThat(grade.failure()).isEmpty();
        assertThat(grade.crashedRows()).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-15")
    void rowsThatPassOrCrashButNeverAssertAreErroredWithTheFirstCrashOnTheBugsOwnLine() {
        IllegalStateException crash = new IllegalStateException("row 2 crashed");
        TimeoutException timeout = new TimeoutException("row 3 timed out");

        Grade grade = GradingRules.grade(VISIBLE, Outcome.PASSED,
                List.of(PASSING_ROW, row(Outcome.OTHER_FAILURE, crash), row(Outcome.TIMED_OUT, timeout)));

        assertThat(grade.verdict()).isEqualTo(Verdict.ERRORED);
        assertThat(grade.failure()).as("the crash the bug's own line shows").containsSame(crash);
        assertThat(grade.crashedRows()).as("the crashed rows the bug's own line does not show")
                .extracting(Row::number, row -> row.grade().failure().orElseThrow())
                .containsExactly(tuple(3, timeout));
    }

    @Test
    void aBugRunWithoutARowIsErroredAndNeverAnEscape() {
        Grade grade = GradingRules.grade(VISIBLE, Outcome.PASSED, List.of());

        assertThat(grade.verdict()).isEqualTo(Verdict.ERRORED);
        assertThat(grade.failure()).isEmpty();
        assertThat(grade.crashedRows()).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void noRowIsGradedAfterAFailingCorrectBuild() {
        assertThatThrownBy(() -> GradingRules.grade(VISIBLE, Outcome.ASSERTION_FAILED, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GRADER-RULE-1");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void aParameterizedTestPassesTheCorrectBuildWhenEveryRowPassed() {
        assertThat(GradingRules.correctBuild(List.of(Outcome.PASSED, Outcome.PASSED))).isEqualTo(Outcome.PASSED);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void theFirstRowThatDidNotPassIsTheOutcomeOfTheCorrectBuild() {
        assertThat(GradingRules.correctBuild(List.of(Outcome.PASSED, Outcome.ASSERTION_FAILED, Outcome.ABORTED)))
                .isEqualTo(Outcome.ASSERTION_FAILED);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-03")
    void aParameterizedTestWithoutARowDidNotRunOnTheCorrectBuild() {
        assertThat(GradingRules.correctBuild(List.of())).isEqualTo(Outcome.DID_NOT_RUN);
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void aCaughtBugShowsTheMessageOfTheAssertionThatCaughtIt() {
        Grade grade = underABug(new AssertionFailedError("status ==> expected: <404> but was: <200>"));

        assertThat(grade.visibleMessage()).contains("status ==> expected: <404> but was: <200>");
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void aHiddenBugThatIsCaughtShowsNoMessage() {
        AssertionError caught = new AssertionError("a secret of the hidden bug");

        Grade grade = GradingRules.grade(HIDDEN, Outcome.PASSED, Outcome.ASSERTION_FAILED, Optional.of(caught));

        assertThat(grade.visibleMessage()).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-GRADER-20")
    void onlyACaughtBugHasAMessage() {
        assertThat(underABug(new IllegalStateException("crashed")).visibleMessage()).as("an errored bug").isEmpty();
        assertThat(GradingRules.grade(VISIBLE, Outcome.PASSED, Outcome.PASSED, Optional.empty()).visibleMessage())
                .as("an escaped bug").isEmpty();
    }

    @Test
    void anAssertionWithoutAMessageShowsNone() {
        assertThat(underABug(new AssertionError()).visibleMessage()).isEmpty();
    }

    @Test
    void aSingleRunHasNoCrashedRows() {
        assertThat(underABug(new NullPointerException("in test code")).crashedRows()).isEmpty();
    }
}
