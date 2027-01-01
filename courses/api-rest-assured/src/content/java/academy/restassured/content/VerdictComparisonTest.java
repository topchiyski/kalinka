package academy.restassured.content;

import academy.core.event.Verdict;
import academy.restassured.content.GradedRunner.BugVerdict;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestExecutionResult;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The comparison of the results page with the IDE catches a broken copy: one run of the reference
 * solution as the IDE showed it, against a faithful page row and against four broken ones.
 */
class VerdictComparisonTest {

    static final String ITEM = "rest-assured/01-first-request/solution-1";
    static final String RUN = "FirstRequestSolutionTest#unknownBookReturns404";
    static final String WHERE = ITEM + ", run " + RUN + ": ";

    static final IdeRun IDE = new IdeRun(RUN, TestExecutionResult.Status.SUCCESSFUL, List.of(
            caught("lesson-01-missing-200-empty", false),
            caught("lesson-01-missing-500", false),
            caught("lesson-01-missing-204", false),
            caught("lesson-01-hidden-bug-1", true)),
            """
              bug-free Shelf                                 PASS
              lesson-01-missing-200-empty                    CAUGHT   expected status code <404> but was <200>.
              lesson-01-missing-500                          CAUGHT   expected status code <404> but was <500>.
              lesson-01-missing-204                          CAUGHT   expected status code <404> but was <204>.
              lesson-01-hidden-bug-1                         CAUGHT   (hidden)
            Lesson 01, solution 1: 4 of 4 bugs caught
            """);

    /** The body of GET /api/progress after that run, as the server sends it. */
    static final String PROGRESS = """
            {"items":[{"item":"rest-assured/01-first-request/solution-1","attempts":1,"lastStatus":"PASSED",
            "lastBugs":[
            {"id":"lesson-01-missing-200-empty","verdict":"CAUGHT","hidden":false},
            {"id":"lesson-01-missing-500","verdict":"CAUGHT","hidden":false},
            {"id":"lesson-01-missing-204","verdict":"CAUGHT","hidden":false},
            {"id":"lesson-01-hidden-bug-1","verdict":"CAUGHT","hidden":true}],
            "lastEventId":"0b0c6f4e-0000-4000-8000-000000000001","lastTs":"2026-11-30T10:00:00.000Z"}],
            "counts":{"events":1,"items":1}}""";

    @Test
    @TestCase("TEST-CONDITION-CONTENT-25")
    void aFaithfulPageRowHasNoDifference() {
        assertThat(differencesWith(PROGRESS)).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-25")
    void aFlippedVerdictIsReportedWithBothValues() {
        String flipped = PROGRESS.replace("{\"id\":\"lesson-01-missing-500\",\"verdict\":\"CAUGHT\"",
                "{\"id\":\"lesson-01-missing-500\",\"verdict\":\"ESCAPED\"");

        assertThat(differencesWith(flipped)).containsExactly(
                WHERE + "the verdict of lesson-01-missing-500 differs. The IDE shows CAUGHT. The page shows ESCAPED.",
                WHERE + "the count of bugs caught differs."
                        + " The IDE shows Lesson 01, solution 1: 4 of 4 bugs caught."
                        + " The page shows Lesson 01, solution 1: 3 of 4 bugs caught.");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-25")
    void aMissingBugIsReportedWithBothLists() {
        String missing = PROGRESS.replace(
                "{\"id\":\"lesson-01-missing-204\",\"verdict\":\"CAUGHT\",\"hidden\":false},\n", "");

        assertThat(differencesWith(missing)).containsExactly(
                WHERE + "the planted bugs differ. The IDE shows lesson-01-missing-200-empty, lesson-01-missing-500,"
                        + " lesson-01-missing-204, lesson-01-hidden-bug-1. The page shows lesson-01-missing-200-empty,"
                        + " lesson-01-missing-500, lesson-01-hidden-bug-1.",
                WHERE + "the count of bugs caught differs."
                        + " The IDE shows Lesson 01, solution 1: 4 of 4 bugs caught."
                        + " The page shows Lesson 01, solution 1: 3 of 3 bugs caught.");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-25")
    void aHintOnAHiddenBugIsReported() {
        String hinted = PROGRESS.replace("\"verdict\":\"CAUGHT\",\"hidden\":true}",
                "\"verdict\":\"CAUGHT\",\"hidden\":true,\"hint\":\"One handler answers every failed lookup with 400\"}");

        assertThat(differencesWith(hinted)).containsExactly(
                WHERE + "lesson-01-hidden-bug-1 is hidden, so it shows no hint. The IDE shows no hint."
                        + " The page shows the hint \"One handler answers every failed lookup with 400\".");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-25")
    void aDifferentStatusIsReportedWithBothValues() {
        String failed = PROGRESS.replace("\"lastStatus\":\"PASSED\"", "\"lastStatus\":\"FAILED\"");

        assertThat(differencesWith(failed)).containsExactly(
                WHERE + "the status differs. The IDE shows SUCCESSFUL, which the page writes as PASSED."
                        + " The page shows FAILED.");
    }

    private static List<String> differencesWith(String progress) {
        PageRow row = PageRow.of(progress, ITEM).orElseThrow(() -> new AssertionError("no row for " + ITEM));
        return VerdictComparison.differences(ITEM, IDE, row);
    }

    private static BugVerdict caught(String bug, boolean hidden) {
        return new BugVerdict(bug, Verdict.CAUGHT, hidden, Optional.empty());
    }
}
