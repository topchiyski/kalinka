package academy.server.page;

import academy.server.Learner;
import academy.server.ingest.Ingestor;
import academy.server.page.HeaderModel.ServerState;
import academy.server.page.MenuEntry.Page;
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
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The header every server-built page shows (screen contract spec TEST-CONDITION-CONTRACT-01 to
 * TEST-CONDITION-CONTRACT-04, frontend spec TEST-CONDITION-FRONTEND-03 and TEST-CONDITION-FRONTEND-13): its model,
 * and the page the server renders from it.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TemplatesTest {

    private static final String RUNNING_TEXT = "Kalinka is running";
    private static final String STOPPED_TEXT = "Kalinka has stopped. Press Start Kalinka in your IDE.";
    private static final String DEV_BANNER = "DEV PROFILE (development profile): ";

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
    Ingestor ingestor;

    @Autowired
    ITemplateEngine templates;

    /** The menu names the seven pages in the order the screen contract fixes. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void theMenuHoldsTheSevenPagesInTheirFixedOrder() {
        HeaderModel header = HeaderModelBuilder.build(Page.TODAY, Optional.empty());

        assertThat(header.menu()).extracting(MenuEntry::words)
                .as("the menu's entries by the key of their words, in the fixed order of the screen contract")
                .containsExactly("menu.today", "menu.lessons", "menu.results", "menu.guides", "menu.skill-card",
                        "menu.help", "menu.about");
    }

    /** Today, Lessons and Results are built so far. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void threePagesAreBuiltSoFar() {
        HeaderModel header = HeaderModelBuilder.build(Page.TODAY, Optional.empty());

        assertThat(header.menu()).extracting(MenuEntry::built)
                .as("the built flags, in menu order: Today, Lessons and Results have a page so far")
                .containsExactly(true, true, true, false, false, false, false);
    }

    /** Today is marked when it is the page shown, and no other entry is. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void todayIsMarkedWhenItIsThePageShown() {
        HeaderModel header = HeaderModelBuilder.build(Page.TODAY, Optional.empty());

        assertThat(header.menu()).extracting(MenuEntry::shown)
                .as("the page the learner is on is marked, and no other")
                .containsExactly(true, false, false, false, false, false, false);
    }

    /** The mark sits on whichever page is shown. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void theMarkFollowsThePageShown() {
        HeaderModel header = HeaderModelBuilder.build(Page.ABOUT, Optional.empty());

        assertThat(header.menu()).extracting(MenuEntry::shown)
                .as("the mark sits on the page asked for, the last entry here")
                .containsExactly(false, false, false, false, false, false, true);
    }

    /** The rendered menu marks Today, with its words, as the page shown. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void theRenderedMenuMarksTodayAsThePageShown() {
        String page = Learner.get(port, "/today");

        assertThat(page).as("Today is in the menu, with its words, marked as the page shown")
                .contains("<a href=\"/today\" aria-current=\"page\">Today</a>");
    }

    /** The rendered menu links no page that is not built. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void theRenderedMenuLinksNoPageThatIsNotBuilt() {
        String page = Learner.get(port, "/today");

        assertThat(page).as("a page that is not built has no entry: no prototype-only link")
                .doesNotContain("/guides").doesNotContain(">Guides<");
    }

    /** Results is one click from Today. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void todayLeadsToResults() {
        assertThat(Learner.get(port, "/today")).as("Results has its entry in the menu of Today")
                .contains("<a href=\"/results\">Results</a>");
    }

    /** Today is one click from Results. */
    @TestCase("TEST-CONDITION-CONTRACT-01")
    @Test
    void resultsLeadBackToToday() {
        assertThat(Learner.get(port, "/results")).as("Results leads back to Today").contains("href=\"/today\"");
    }

    /** The header model knows exactly three server states. */
    @TestCase("TEST-CONDITION-CONTRACT-02")
    @Test
    void theServerStateIsOneOfThreeModelValues() {
        assertThat(ServerState.values()).extracting(ServerState::attribute)
                .as("the server states the header model knows, as the page carries them")
                .containsExactly("running", "reconnecting", "stopped");
    }

    /** A page the server renders carries the running state from its model. */
    @TestCase("TEST-CONDITION-CONTRACT-02")
    @Test
    void aPageTheServerRendersSaysTheServerIsRunning() {
        HeaderModel header = HeaderModelBuilder.build(Page.TODAY, Optional.empty());

        String page = Learner.get(port, "/today");

        assertThat(header.state()).as("a server that renders a page answers, so it is running")
                .isEqualTo(ServerState.RUNNING);
        assertThat(page).as("the page carries the model's state, worked out in Java, never in a template")
                .contains("data-server-state=\"running\"");
    }

    /** Both server texts are in the page from the moment it is rendered. */
    @TestCase("TEST-CONDITION-CONTRACT-03")
    @Test
    void thePageHoldsBothServerTextsFromTheMomentItIsRendered() {
        String page = Learner.get(port, "/today");

        assertThat(page).as("the running text, word for word").contains(RUNNING_TEXT);
        assertThat(page).as("the stopped text, word for word: a stopped server cannot send it later")
                .contains(STOPPED_TEXT);
    }

    /** The model holds a dev profile exactly when the home is not the default one. */
    @TestCase("TEST-CONDITION-CONTRACT-04")
    @Test
    void theModelHoldsTheDevProfileExactlyWhenTheHomeIsNotTheDefault() {
        HeaderModel development = HeaderModelBuilder.build(Page.TODAY, Optional.of("D:\\work\\kalinka-home"));
        HeaderModel learner = HeaderModelBuilder.build(Page.TODAY, Optional.empty());

        assertThat(development.devProfile()).as("a development profile is named by its path")
                .contains("D:\\work\\kalinka-home");
        assertThat(learner.devProfile()).as("the default home has no dev profile").isEmpty();
    }

    /** The default home renders a header with no dev banner. */
    @TestCase("TEST-CONDITION-CONTRACT-04")
    @Test
    void theDefaultHomeRendersNoDevBanner() {
        String header = render(HeaderModelBuilder.build(Page.TODAY, Optional.empty()));

        assertThat(header).as("control: the header was rendered").contains(RUNNING_TEXT);
        assertThat(header).as("the default home shows no dev banner").doesNotContain("DEV PROFILE");
    }

    /** A home that is not the default one is named in the dev banner of the page. */
    @TestCase("TEST-CONDITION-FRONTEND-03")
    @Test
    void aHomeThatIsNotTheDefaultShowsTheDevBannerWithItsPath() {
        String devProfile = ingestor.progress().devProfile().orElseThrow();

        String page = Learner.get(port, "/today");

        assertThat(page).as("a test home is not the default home, so the page names it in the banner")
                .contains(DEV_BANNER + devProfile);
    }

    /** While the server answers, the header reads "Kalinka is running". */
    @TestCase("TEST-CONDITION-FRONTEND-13")
    @Test
    void theHeaderReadsKalinkaIsRunningWhileTheServerAnswers() {
        String page = Learner.get(port, "/today");

        assertThat(page).as("the state for which the stylesheet shows the running text")
                .contains("data-server-state=\"running\"");
        assertThat(page).as("the running text").contains(RUNNING_TEXT);
    }

    private String render(HeaderModel header) {
        return templates.process("fragments/header", Set.of("header"),
                new Context(Locale.ENGLISH, Map.of("header", header)));
    }
}
