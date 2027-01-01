package academy.restassured.content;

import academy.junit.GradedAgainstBugs;
import academy.restassured.content.GradedRunner.GradedRun;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Runs checks in one JVM through the grading engine, as an IDE would, and names the first red one.
 * The report says which check was red, in which run, and why. A check runs twenty times or once: a test
 * a learner reads that passes once but not every time teaches the wrong thing.
 */
final class TwentyRuns {

    static final int RUNS = 20;

    /** One check: its name, the test it runs, how many runs it gets, and when a run counts as green. */
    record Check(String name, Method test, int runs, Predicate<GradedRun> green) {

        /** An example or a reference solution: it passes on every one of the twenty runs. */
        static Check passesTwentyTimes(String name, Method test) {
            return new Check(name, test, RUNS, GradedRun::passed);
        }

        /**
         * A probe: its node is red by design, so it counts as green when the run was graded. One run is
         * enough, because the probes test the bugs, not what a learner reads.
         */
        static Check gradedOnce(String name, Method test) {
            return new Check(name, test, 1, GradedRun::graded);
        }
    }

    /** The first check that was red, its run counted from 1, the verdict of that run and the reason the run gave. */
    record FirstRed(String check, int run, String verdict, String reason) {
    }

    private TwentyRuns() {
    }

    static Optional<FirstRed> firstRed(List<Check> checks) {
        for (int run = 1; run <= RUNS; run++) {
            for (Check check : checks) {
                if (run > check.runs()) {
                    continue;
                }
                GradedRun outcome = GradedRunner.run(check.test());
                if (!check.green().test(outcome)) {
                    return Optional.of(new FirstRed(check.name(), run, verdictOf(check, outcome),
                            outcome.failure().orElse("no message")));
                }
            }
        }
        return Optional.empty();
    }

    private static String verdictOf(Check check, GradedRun outcome) {
        // GRADER-RULE-1: a graded test that failed on the bug-free Shelf gets no verdicts at all.
        boolean notGraded = check.test().isAnnotationPresent(GradedAgainstBugs.class) && !outcome.graded();
        return notGraded ? "not graded" : "failed";
    }
}
