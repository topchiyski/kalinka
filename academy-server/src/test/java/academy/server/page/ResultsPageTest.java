package academy.server.page;

import academy.server.Learner;
import academy.server.page.ResultsModel.BugEntry;
import academy.server.page.ResultsModel.BugVerdict;
import academy.server.page.ResultsModel.LastRun;
import academy.server.page.ResultsModel.LessonLink;
import academy.server.page.ResultsModel.RunState;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Results page (frontend spec TEST-CONDITION-FRONTEND-01, TEST-CONDITION-FRONTEND-11): the last runs with each
 * planted bug's verdict in words beside its sign, rendered by the server, and the part of the page that loads them
 * again on a change.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ResultsPageTest {

    private static final String HINT = "Which status does an unknown book get?";
    private static final BugEntry CAUGHT = new BugEntry("bug-caught", BugVerdict.CAUGHT, false, Optional.empty());
    private static final BugEntry ESCAPED = new BugEntry("bug-escaped", BugVerdict.ESCAPED, false, Optional.of(HINT));
    private static final BugEntry ERRORED = new BugEntry("bug-errored", BugVerdict.ERRORED, false, Optional.empty());

    @TempDir
    static Path home;

    /** The test's own academy home, never the learner's. */
    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    ITemplateEngine templates;

    /** The Results page marks Results in the menu as the page shown. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void theResultsPageMarksResultsInTheMenu() {
        String page = Learner.get(port, "/results");

        assertThat(page).as("Results is in the menu, with its words, marked as the page shown")
                .contains("<a href=\"/results\" aria-current=\"page\">Results</a>");
    }

    /** Before the first run, the list says where a result comes from. */
    @Test
    void aNewHomeSaysThatNothingHasRunYet() {
        String list = Learner.get(port, "/results/list");

        assertThat(list).as("the empty state, word for word")
                .contains(">No test runs yet. Run a lesson test in your IDE and it shows up here.<");
    }

    /** Each verdict stands in words beside a sign of its own, so none rests on color alone. */
    @TestCase("TEST-CONDITION-FRONTEND-01")
    @Test
    void eachVerdictStandsInWordsBesideItsOwnSign() {
        String list = render(run(RunState.GRADED, "FAILED", CAUGHT, ESCAPED, ERRORED));

        assertThat(list).as("a caught bug").containsPattern("sign sign-caught\"[^>]*></span>\\s*<strong[^>]*>Caught<");
        assertThat(list).as("an escaped bug")
                .containsPattern("sign sign-escaped\"[^>]*></span>\\s*<strong[^>]*>Escaped<");
        assertThat(list).as("an errored bug")
                .containsPattern("sign sign-errored\"[^>]*></span>\\s*<strong[^>]*>Errored: crashed, not counted<");
    }

    /** An escaped bug shows its hint. */
    @TestCase("TEST-CONDITION-FRONTEND-01")
    @Test
    void anEscapedBugShowsItsHint() {
        String list = render(run(RunState.GRADED, "FAILED", ESCAPED));

        assertThat(list).as("the hint, after its label").contains(">Hint: " + HINT + "<");
    }

    /** The two counts of the last run, never a percentage. */
    @TestCase("TEST-CONDITION-FRONTEND-01")
    @Test
    void theCountsLineIsTwoCountsNeverAPercentage() {
        String list = render(run(RunState.GRADED, "FAILED", CAUGHT, ESCAPED, ERRORED));

        assertThat(list).as("one caught of three").contains(">Bugs caught: 1 of 3<");
        assertThat(list).as("two counts, never a percentage").doesNotContain("%");
    }

    /** A hidden bug is marked as hidden. */
    @TestCase("TEST-CONDITION-CONTRACT-15")
    @Test
    void aHiddenBugIsMarkedAsHidden() {
        BugEntry hidden = new BugEntry("bug-hidden", BugVerdict.ESCAPED, true, Optional.empty());

        assertThat(render(run(RunState.GRADED, "FAILED", hidden))).as("the hidden bug's ID and its mark")
                .containsPattern(">bug-hidden</code>\\s*<span[^>]*>\\(hidden\\)<");
        assertThat(render(run(RunState.GRADED, "FAILED", CAUGHT))).as("control: a visible bug has no mark")
                .doesNotContain("(hidden)");
    }

    /** A run that was not graded has a state of its own, in words beside a sign, and shows no bug. */
    @TestCase("TEST-CONDITION-FRONTEND-11")
    @Test
    void aRunThatWasNotGradedHasItsOwnState() {
        String list = render(run(RunState.NOT_GRADED, "FAILED"));

        assertThat(list).as("the state's sign, words and sentence")
                .containsPattern("sign sign-not-graded\"[^>]*></span>\\s*"
                        + "<strong>Not graded</strong>\\s*"
                        + "<span>Make your test pass against the bug-free Shelf first\\.<");
        assertThat(list).as("a run that was not graded shows no bug as caught").doesNotContain("Caught")
                .doesNotContain("Bugs caught");
    }

    /** A run that errored has a state of its own, in words beside a sign, and shows no bug. */
    @TestCase("TEST-CONDITION-FRONTEND-11")
    @Test
    void aRunThatErroredHasItsOwnState() {
        String list = render(run(RunState.ERRORED, "ABORTED"));

        assertThat(list).as("the state's sign, words and sentence")
                .containsPattern("sign sign-errored\"[^>]*></span>\\s*"
                        + "<strong>Errored</strong>\\s*"
                        + "<span>The test did not run to its end, so no bug counts as caught\\.<");
        assertThat(list).as("an errored run shows no bug as caught").doesNotContain("Bugs caught");
    }

    /** A run is named by its lesson, a link to the lesson's page. */
    @Test
    void aRunLinksToItsLesson() {
        String list = render(run(RunState.GRADED, "FAILED", ESCAPED));

        assertThat(list).as("the lesson's title, linking to its page").contains(
                "<a href=\"/lessons/rest-assured/01-first-request\">The status code that lies</a>");
    }

    /** Beside its lesson, a run shows which exercise it is. */
    @Test
    void aRunShowsItsExercise() {
        String list = render(run(RunState.GRADED, "FAILED", ESCAPED));

        assertThat(list).as("the exercise's words, from the product").contains(">Exercise 1<");
    }

    /** A run shows the item's attempts. */
    @Test
    void aRunShowsItsAttempts() {
        String list = render(run(RunState.GRADED, "FAILED", ESCAPED));

        assertThat(list).as("the attempts, after their label").contains(">Attempts: 3<");
    }

    /** A run shows its last status. */
    @Test
    void aRunShowsItsLastStatus() {
        String list = render(run(RunState.GRADED, "FAILED", ESCAPED));

        assertThat(list).as("the last status, after its label").contains(">Last status: FAILED<");
    }

    /** A learner's own text in a hint is text on the page, never markup. */
    @Test
    void aHintIsNeverReadAsMarkup() {
        BugEntry bug = new BugEntry("bug", BugVerdict.ESCAPED, false, Optional.of("<b>bold</b>"));

        assertThat(render(run(RunState.GRADED, "FAILED", bug))).as("the hint's markup, escaped")
                .contains("&lt;b&gt;bold&lt;/b&gt;").doesNotContain("<b>");
    }

    /** Both words about the live connection are in the page from the start, since a stopped server sends none. */
    @TestCase("TEST-CONDITION-CONTRACT-17")
    @Test
    void thePageHoldsBothConnectionTextsFromTheStart() {
        String page = Learner.get(port, "/results");

        assertThat(page).as("live, and the sentence that marks a stale result").contains(">Live<",
                ">These results may be out of date: this page lost its connection to Kalinka.<");
    }

    /** The Results page asks the server for its list, and again whenever the page hears that progress changed. */
    @Test
    void theResultsPageAsksForItsListAgainWhenProgressChanges() {
        String page = Learner.get(port, "/results");

        assertThat(page).as("the address of the list's part").contains("hx-get=\"/results/list\"");
        assertThat(page).as("loaded with the page, and again on the event the page script fires")
                .contains("hx-trigger=\"load, kalinka-changed from:body\"");
    }

    private String render(LastRun run) {
        return templates.process("fragments/results-list", Set.of("results-list"),
                new Context(Locale.ENGLISH, Map.of("results", new ResultsModel(List.of(run)))));
    }

    private static LastRun run(RunState state, String status, BugEntry... bugs) {
        return new LastRun("rest-assured/01-first-request/exercise-1",
                Optional.of(new LessonLink("The status code that lies", "/lessons/rest-assured/01-first-request")),
                Optional.of(1), 3, status, state, List.of(bugs));
    }
}
