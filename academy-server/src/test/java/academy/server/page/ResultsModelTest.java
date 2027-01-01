package academy.server.page;

import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.page.ResultsModel.BugEntry;
import academy.server.page.ResultsModel.BugVerdict;
import academy.server.page.ResultsModel.LastRun;
import academy.server.page.ResultsModel.LessonLink;
import academy.server.page.ResultsModel.RunNote;
import academy.server.page.ResultsModel.RunState;
import academy.server.progress.BugView;
import academy.server.progress.Catch;
import academy.server.progress.ItemSummary;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The model of Results (screen contract spec TEST-CONDITION-CONTRACT-14 and TEST-CONDITION-CONTRACT-15): whether the
 * run was graded, and what a hidden bug never shows. Each planted bug with its verdict and its hint is checked here
 * too: it is the part of TEST-CONDITION-CONTRACT-13 that is built, and the caught message is the part that is not.
 */
class ResultsModelTest {

    private static final CatalogItem THEORY = item("rest-assured/01-first-request/theory-1", "theory");
    private static final CatalogItem FIRST = item("rest-assured/01-first-request/exercise-1", "exercise");
    private static final CatalogItem SECOND = item("rest-assured/01-first-request/exercise-2", "exercise");
    private static final CatalogItem RED_TEST = item("rest-assured/01-first-request/red-test-1", "red-test");
    private static final CatalogItem LATER = item("rest-assured/02-response-bodies/exercise-1", "exercise");
    private static final Lesson LESSON_ONE = lesson("rest-assured/01-first-request", 1, "The status code that lies",
            THEORY, FIRST, SECOND, RED_TEST);
    private static final Lesson LESSON_TWO =
            lesson("rest-assured/02-response-bodies", 2, "Right shape, wrong data", LATER);
    private static final List<Lesson> CATALOG = List.of(LESSON_ONE, LESSON_TWO);
    private static final String HINT = "Which status does an unknown book get?";
    private static final BugView CAUGHT = new BugView("bug-caught", "CAUGHT", false, HINT);
    private static final BugView ESCAPED = new BugView("bug-escaped", "ESCAPED", false, HINT);
    private static final BugView ERRORED = new BugView("bug-errored", "ERRORED", false, HINT);

    /** Each planted bug keeps the verdict of the last run, in the run's order. */
    @Test
    void eachPlantedBugKeepsItsVerdict() {
        LastRun run = onlyRun(summary(FIRST, "FAILED", CAUGHT, ESCAPED, ERRORED));

        assertThat(run.bugs()).extracting(BugEntry::verdict).as("the verdicts of the three bugs, in the run's order")
                .containsExactly(BugVerdict.CAUGHT, BugVerdict.ESCAPED, BugVerdict.ERRORED);
    }

    /** Only the caught verdict counts as caught. */
    @Test
    void onlyACaughtBugCounts() {
        LastRun run = onlyRun(summary(FIRST, "FAILED", CAUGHT, ESCAPED, ERRORED));

        assertThat(run.caught()).as("one bug caught, one escaped and one errored").isEqualTo(1L);
    }

    /** Only a visible bug that escaped shows its hint. */
    @Test
    void onlyAVisibleEscapedBugShowsItsHint() {
        LastRun run = onlyRun(summary(FIRST, "FAILED", CAUGHT, ESCAPED, ERRORED));

        assertThat(run.bugs()).extracting(BugEntry::hintShown)
                .as("the hints of a caught, an escaped and an errored bug, each reported with one")
                .containsExactly(List.of(), List.of(HINT), List.of());
    }

    /** A visible bug that escaped and has no hint, or an empty one, shows none. */
    @Test
    void anEscapedBugWithNoHintShowsNone() {
        LastRun run = onlyRun(summary(FIRST, "FAILED", new BugView("no-hint", "ESCAPED", false, null),
                new BugView("empty-hint", "ESCAPED", false, "")));

        assertThat(run.bugs()).extracting(BugEntry::hintShown).as("no hint, and an empty one")
                .containsExactly(List.of(), List.of());
    }

    /** Each verdict names its words by the key the page reads from messages.properties. */
    @Test
    void eachVerdictNamesTheKeyOfItsWords() {
        assertThat(BugVerdict.values()).extracting(BugVerdict::words)
                .as("the message keys of caught, escaped and errored")
                .containsExactly("verdict.caught", "verdict.escaped", "verdict.errored");
    }

    /** Each verdict has a sign of its own beside its words. */
    @Test
    void eachVerdictHasASignOfItsOwn() {
        assertThat(BugVerdict.values()).extracting(BugVerdict::sign)
                .as("the stylesheet's names of the three signs")
                .containsExactly("sign-caught", "sign-escaped", "sign-errored");
    }

    /** A run that reports planted bugs was graded, whether or not one escaped. */
    @TestCase("TEST-CONDITION-CONTRACT-14")
    @Test
    void aRunThatReportsPlantedBugsWasGraded() {
        assertThat(onlyRun(summary(FIRST, "PASSED", CAUGHT)).state()).as("every bug caught")
                .isEqualTo(RunState.GRADED);
        assertThat(onlyRun(summary(FIRST, "FAILED", ESCAPED)).state()).as("a bug escaped").isEqualTo(RunState.GRADED);
    }

    /** A run that failed and reports no planted bug failed on the bug-free Shelf: it was not graded. */
    @TestCase("TEST-CONDITION-CONTRACT-14")
    @Test
    void aFailedRunWithNoPlantedBugWasNotGraded() {
        LastRun run = onlyRun(summary(FIRST, "FAILED"));

        assertThat(run.state()).as("the run on the bug-free Shelf failed").isEqualTo(RunState.NOT_GRADED);
    }

    /** An aborted run errored. */
    @TestCase("TEST-CONDITION-CONTRACT-14")
    @Test
    void anAbortedRunErrored() {
        LastRun run = onlyRun(summary(FIRST, "ABORTED"));

        assertThat(run.state()).as("status ABORTED").isEqualTo(RunState.ERRORED);
    }

    /** An aborted run counts no bug as caught, even one it reports. */
    @TestCase("TEST-CONDITION-CONTRACT-14")
    @Test
    void anAbortedRunCountsNoBugAsCaught() {
        LastRun run = onlyRun(summary(FIRST, "ABORTED", CAUGHT));

        assertThat(run.caught()).as("an errored run counts no bug as caught").isZero();
    }

    /** A graded run needs no note; a run that was not graded and one that errored each say so in their own words. */
    @TestCase("TEST-CONDITION-CONTRACT-14")
    @Test
    void onlyARunThatWasNotGradedOrErroredHasANote() {
        assertThat(RunState.values()).extracting(RunState::noteShown)
                .as("the notes of a graded run, one that was not graded and one that errored")
                .containsExactly(List.of(),
                        List.of(new RunNote("run.not-graded", "run.not-graded.why", "sign-not-graded")),
                        List.of(new RunNote("run.errored", "run.errored.why", "sign-errored")));
    }

    /** The counts show for a run that reports planted bugs, and for no other. */
    @TestCase("TEST-CONDITION-CONTRACT-14")
    @Test
    void onlyARunWithPlantedBugsIsCounted() {
        assertThat(onlyRun(summary(FIRST, "FAILED", ESCAPED)).counted()).as("one bug, none caught").isTrue();
        assertThat(onlyRun(summary(FIRST, "PASSED")).counted()).as("a test that is not graded against bugs").isFalse();
    }

    /** A hidden bug is shown by its ID only: a hint is left out even when one is reported. */
    @TestCase("TEST-CONDITION-CONTRACT-15")
    @Test
    void aHiddenBugIsShownByItsIdOnly() {
        LastRun run = onlyRun(summary(FIRST, "FAILED", new BugView("bug-hidden", "ESCAPED", true, HINT)));
        BugEntry bug = run.bugs().getFirst();

        assertThat(bug.id()).as("the hidden bug's ID").isEqualTo("bug-hidden");
        assertThat(bug.hidden()).as("the page marks it as hidden").isTrue();
        assertThat(bug.hintShown()).as("no hint on a hidden bug").isEmpty();
    }

    /** Before the first run there is nothing to show, and the page says so. */
    @Test
    void beforeTheFirstRunThereIsNothingYet() {
        assertThat(ResultsModelBuilder.build(CATALOG, List.of()).nothingYet()).as("no run yet").isTrue();
        assertThat(build(summary(FIRST, "PASSED", CAUGHT)).nothingYet()).as("control: one run").isFalse();
    }

    /** Runs stand in lesson and item order, whatever the order of the progress answer. */
    @Test
    void runsStandInTheOrderOfTheCourse() {
        ResultsModel model = build(summary(LATER, "PASSED", CAUGHT), summary(RED_TEST, "PASSED", CAUGHT),
                summary(SECOND, "PASSED", CAUGHT), summary(FIRST, "PASSED", CAUGHT));

        assertThat(model.runs()).extracting(LastRun::item).as("lesson 01's items in its order, then lesson 02's")
                .containsExactly(FIRST.id(), SECOND.id(), RED_TEST.id(), LATER.id());
    }

    /** An exercise is named by its lesson, a link to the lesson's page. */
    @Test
    void anExerciseIsNamedByItsLesson() {
        LastRun run = onlyRun(summary(SECOND, "PASSED", CAUGHT));

        assertThat(run.lessonShown()).as("the lesson's title and the address of its page")
                .containsExactly(new LessonLink("The status code that lies", "/lessons/rest-assured/01-first-request"));
    }

    /** Under its lesson an exercise is named by its number, as on Lessons, never by its ID. */
    @Test
    void anExerciseIsNamedByItsNumberNeverByItsId() {
        LastRun run = onlyRun(summary(SECOND, "PASSED", CAUGHT));

        assertThat(run.numberShown()).as("the second exercise of its lesson").containsExactly(2);
        assertThat(run.itemShown()).as("an exercise's ID is never shown").isEmpty();
    }

    /** An item that is not an exercise has no number, so it is named by its ID, under its lesson. */
    @Test
    void anItemThatIsNotAnExerciseIsNamedByItsId() {
        LastRun run = onlyRun(summary(RED_TEST, "PASSED", CAUGHT));

        assertThat(run.numberShown()).as("a red test has no exercise number").isEmpty();
        assertThat(run.itemShown()).as("its ID instead").containsExactly(RED_TEST.id());
    }

    /** A run of an item no lesson of the clone holds is shown last, by its ID: no run is ever left out. */
    @Test
    void anItemNoLessonHoldsIsShownLastByItsId() {
        CatalogItem unknown = item("another-course/01-start/exercise-1", "exercise");

        ResultsModel model = build(summary(unknown, "PASSED", CAUGHT), summary(FIRST, "PASSED", CAUGHT));

        assertThat(model.runs()).extracting(LastRun::itemShown).as("the known exercise, then the unknown one's ID")
                .containsExactly(List.of(), List.of(unknown.id()));
        assertThat(model.runs().getLast().lessonShown()).as("no lesson to link").isEmpty();
    }

    /** The attempts are the progress answer's own. */
    @Test
    void theAttemptsAreTheProgressAnswersOwn() {
        LastRun run = onlyRun(summary(FIRST, "FAILED", ESCAPED));

        assertThat(run.attempts()).as("the attempts since the last reset").isEqualTo(3L);
    }

    /** The last status is the progress answer's own. */
    @Test
    void theLastStatusIsTheProgressAnswersOwn() {
        LastRun run = onlyRun(summary(FIRST, "FAILED", ESCAPED));

        assertThat(run.status()).as("the last status, as the test's JVM reported it").isEqualTo("FAILED");
    }

    private static LastRun onlyRun(ItemSummary summary) {
        return build(summary).runs().getFirst();
    }

    private static ResultsModel build(ItemSummary... summaries) {
        return ResultsModelBuilder.build(CATALOG, List.of(summaries));
    }

    private static CatalogItem item(String id, String type) {
        return new CatalogItem(id, type, List.of(), 3, 1, false);
    }

    private static Lesson lesson(String id, int order, String title, CatalogItem... items) {
        return new Lesson(id, "rest-assured", order, title, "I can test it.", List.of(items));
    }

    private static ItemSummary summary(CatalogItem item, String status, BugView... bugs) {
        return new ItemSummary(item.id(), 3, status, List.of(bugs), "event-1", "2026-12-29T08:00:00.000Z", false,
                new Catch(0, 3));
    }
}
