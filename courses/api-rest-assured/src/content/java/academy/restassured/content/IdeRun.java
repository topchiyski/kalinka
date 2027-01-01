package academy.restassured.content;

import academy.restassured.content.GradedRunner.BugVerdict;
import org.junit.platform.engine.TestExecutionResult;

import java.util.List;

/**
 * What the IDE showed for one run of a lesson test: the test's result, the verdicts the grading
 * engine published, in publication order, and what the run printed.
 */
record IdeRun(String test, TestExecutionResult.Status status, List<BugVerdict> verdicts, String printed) {

    IdeRun {
        verdicts = List.copyOf(verdicts);
    }
}
