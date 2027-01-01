package academy.server.progress;

import academy.core.event.Envelope;
import academy.core.event.Event;
import academy.core.event.LessonViewed;
import academy.core.event.PlanSet;
import academy.core.event.ProgressReset;
import academy.core.event.Rhythm;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.server.catalog.LessonCatalog;
import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static java.time.DayOfWeek.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;

/** The progress read model on the real course catalog (TEST-CONDITION-API-06 to TEST-CONDITION-API-09). */
class ProgressReadModelTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final LessonCatalog COURSE = LessonCatalog.read(Path.of("").toAbsolutePath(), warning -> { });
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private static final ZoneId SOFIA = ZoneId.of("Europe/Sofia");
    private static final ZoneId LOS_ANGELES = ZoneId.of("America/Los_Angeles");
    private static final String EXERCISE = "rest-assured/01-first-request/exercise-1";
    private static final String ZERO_STATE = "{\"items\":[],\"counts\":{\"events\":0,\"items\":0},"
            + "\"courses\":[{\"course\":\"rest-assured\",\"itemsComplete\":0,\"itemsTotal\":11,"
            + "\"firstAttempt\":{\"caught\":0,\"total\":0},\"hiddenBugs\":{\"caught\":0,\"total\":0}}]}";

    private final List<String> warnings = new ArrayList<>();
    private final ReadModel model = new ReadModel(COURSE, warnings::add);

    @TestCase("TEST-CONDITION-API-06")
    @Test
    void theZeroStateIsTheDocumentedAnswer() {
        assertThat(json(model.view(NOW, Optional.empty()))).as("the zero state").isEqualTo(ZERO_STATE);
    }

    @TestCase("TEST-CONDITION-API-06")
    @Test
    void theZeroStateStartsWithTheVersionZeroAnswerThatTheSelfTestChecks() {
        // tools/launcher/Academy.java checks this prefix in its self-test, step 4.
        assertThat(json(model.view(NOW, Optional.empty()))).as("the prefix the self-test checks")
                .startsWith("{\"items\":[],\"counts\":{\"events\":0,\"items\":0},");
    }

    @TestCase("TEST-CONDITION-API-06")
    @Test
    void theZeroStateValidatesAgainstTheProgressSchema() throws IOException {
        assertThat(schemaErrors(json(model.view(NOW, Optional.empty())))).as("schema errors").isEmpty();
    }

    @TestCase("TEST-CONDITION-API-06")
    @Test
    void aFullAnswerValidatesAgainstTheProgressSchema() throws IOException {
        String full = fullAnswer();

        assertThat(schemaErrors(full)).as("schema errors in " + full).isEmpty();
    }

    @TestCase("TEST-CONDITION-API-06")
    @Test
    void aFullAnswerHoldsEveryOptionalFieldAndNoNull() {
        String full = fullAnswer();

        assertThat(full).as("a full answer holds the plan and the dev profile, and no null")
                .doesNotContain("null").contains("\"plan\":").contains("\"devProfile\":");
    }

    @TestCase("TEST-CONDITION-API-07")
    @Test
    void theFirstAttemptRateUsesOnlyTheFirstAttempt() {
        escapedOnceThenCaughtTwice();

        ProgressView view = model.view(NOW, Optional.empty());

        assertThat(view.items().getFirst().firstAttempt()).as("the item's first attempt, visible bugs only")
                .isEqualTo(new Catch(0, 3));
        assertThat(view.courses().getFirst().firstAttempt()).as("the course's first-attempt catch")
                .isEqualTo(new Catch(0, 3));
    }

    @TestCase("TEST-CONDITION-API-07")
    @Test
    void aLaterAttemptThatCatchesEveryVisibleBugCompletesTheItem() {
        escapedOnceThenCaughtTwice();

        ProgressView view = model.view(NOW, Optional.empty());

        assertThat(view.items().getFirst().complete()).as("the item is complete").isTrue();
        assertThat(view.courses().getFirst().itemsComplete()).as("the course counts it complete").isEqualTo(1);
    }

    @TestCase("TEST-CONDITION-API-08")
    @Test
    void everyVisibleBugCaughtCompletesTheItemThoughTheHiddenBugEscaped() {
        model.apply(finished(EXERCISE, NOW, caught("v1"), caught("v2"), caught("v3"), hidden("h1", Verdict.ESCAPED)));

        ProgressView view = model.view(NOW, Optional.empty());

        assertThat(view.items().getFirst().complete()).as("complete with the hidden bug escaped").isTrue();
    }

    @TestCase("TEST-CONDITION-API-08")
    @Test
    void anEscapedHiddenBugCountsOnlyInTheHiddenCatch() {
        model.apply(finished(EXERCISE, NOW, caught("v1"), caught("v2"), caught("v3"), hidden("h1", Verdict.ESCAPED)));

        ProgressView view = model.view(NOW, Optional.empty());

        assertThat(view.items().getFirst().firstAttempt()).as("the visible catch leaves the hidden bug out")
                .isEqualTo(new Catch(3, 3));
        assertThat(view.courses().getFirst().hiddenBugs()).as("the hidden catch counts it").isEqualTo(new Catch(0, 1));
    }

    @Test
    void anAttemptWithoutBugsNeverCompletesAnItem() {
        model.apply(finished("rest-assured/01-first-request/example-1", NOW));

        assertThat(model.view(NOW, Optional.empty()).items().getFirst().complete()).as("complete").isFalse();
    }

    @Test
    void aFinalProjectItemIsCompleteWhenOneAttemptCaughtAllItsHiddenBugs() {
        model.apply(finished("rest-assured/08-maintainable-suites-and-final-project/exercise-2", NOW,
                hidden("c1", Verdict.CAUGHT), hidden("c2", Verdict.ESCAPED)));
        model.apply(finished("rest-assured/08-maintainable-suites-and-final-project/exercise-2", NOW,
                hidden("c1", Verdict.CAUGHT), hidden("c2", Verdict.CAUGHT)));

        ProgressView view = model.view(NOW, Optional.empty());

        assertThat(view.items().getFirst().complete()).as("complete").isTrue();
        assertThat(view.courses().getFirst().hiddenBugs()).as("best attempt's hidden catch").isEqualTo(new Catch(2, 2));
    }

    @TestCase("TEST-CONDITION-API-09")
    @Test
    void sundayNightAndMondayMorningFallInTheirLocalWeeksEastOfUtc() {
        assertTheWeekBoundaryIsLocal(SOFIA);
    }

    @TestCase("TEST-CONDITION-API-09")
    @Test
    void sundayNightAndMondayMorningFallInTheirLocalWeeksWestOfUtc() {
        assertTheWeekBoundaryIsLocal(LOS_ANGELES);
    }

    @TestCase("TEST-CONDITION-API-09")
    @Test
    void aWeekIsKeptAgainstThePlanInForceAtItsStart() {
        // Plan Tuesday and Thursday from Sunday 22 Nov; Monday, Wednesday and Friday from Wednesday 2 Dec.
        model.apply(plan(at(SOFIA, "2026-11-22T10:00"), SOFIA, TUESDAY, THURSDAY));
        practice(SOFIA, "2026-11-20T09:00"); // before the first plan: never counted
        practice(SOFIA, "2026-11-24T09:00", "2026-11-26T09:00"); // week of 23 Nov: 2 of 2, kept
        practice(SOFIA, "2026-11-30T09:00");
        model.apply(plan(at(SOFIA, "2026-12-02T08:00"), SOFIA, MONDAY, WEDNESDAY, FRIDAY));
        practice(SOFIA, "2026-12-02T09:00"); // week of 30 Nov: 2 of the 2 in force on Monday, kept
        practice(SOFIA, "2026-12-07T09:00"); // this week: 1 so far

        PlanView plan = model.view(at(SOFIA, "2026-12-10T12:00"), Optional.empty()).plan().orElseThrow();

        assertThat(plan.days()).as("the plan in force now").containsExactly(MONDAY, WEDNESDAY, FRIDAY);
        assertThat(plan.thisWeek()).as("this week").isEqualTo(new ThisWeek(3, 1));
        assertThat(plan.weeksKept()).as("weeks kept").isEqualTo(2);
    }

    @Test
    void anEmptyListOfDaysClearsThePlan() {
        model.apply(plan(NOW.minusSeconds(60), SOFIA, TUESDAY));
        model.apply(plan(NOW.minusSeconds(30), SOFIA));

        assertThat(model.view(NOW, Optional.empty()).plan()).as("plan").isEmpty();
        assertThat(json(model.view(NOW, Optional.empty()))).as("the answer leaves the plan out").doesNotContain("plan");
    }

    @Test
    void aPlanLineWithoutAPlanReadsAsNoPlanWithOneWarning() {
        model.apply(plan(NOW.minusSeconds(60), SOFIA, TUESDAY));
        PlanSet envelopeOnly = new PlanSet(envelope(NOW.minusSeconds(30)));

        model.apply(envelopeOnly);

        assertThat(model.view(NOW, Optional.empty()).plan()).as("plan").isEmpty();
        assertThat(warnings).as("warnings").singleElement().asString().contains(envelopeOnly.id());
    }

    @Test
    void aPlanWithoutATimeLeavesTheTimeOutOfTheAnswer() {
        model.apply(plan(NOW.minusSeconds(60), SOFIA, TUESDAY));

        assertThat(json(model.view(NOW, Optional.empty()))).as("no time field, and no null in its place")
                .doesNotContain("\"time\"");
    }

    @Test
    void aResetClearsTheItemsThePracticeAndThePlan() {
        model.apply(plan(NOW.minusSeconds(60), SOFIA, TUESDAY));
        model.apply(finished(EXERCISE, NOW, caught("v1")));

        model.reset();

        assertThat(json(model.view(NOW, Optional.empty()))).as("the answer after a reset").isEqualTo(ZERO_STATE);
    }

    @Test
    void noFieldNamesALossOrAStreak() {
        model.apply(plan(NOW.minusSeconds(60), SOFIA, TUESDAY, THURSDAY));
        model.apply(finished(EXERCISE, NOW.minusSeconds(30), caught("v1")));

        assertThat(json(model.view(NOW, Optional.empty())).toLowerCase()).as("no field frames a loss")
                .doesNotContain("streak", "missed", "broken", "lost", "failed");
    }

    private void assertTheWeekBoundaryIsLocal(ZoneId zone) {
        model.apply(plan(at(zone, "2026-11-23T10:00"), zone, TUESDAY, THURSDAY));
        practice(zone, "2026-12-05T10:00", "2026-12-06T23:59", "2026-12-07T00:00");

        PlanView plan = model.view(at(zone, "2026-12-07T12:00"), Optional.empty()).plan().orElseThrow();

        assertThat(plan.thisWeek()).as("Monday 7 Dec only, in " + zone).isEqualTo(new ThisWeek(2, 1));
        assertThat(plan.weeksKept()).as("Saturday and Sunday kept the week of 30 Nov, in " + zone).isEqualTo(1);
        assertThat(plan.zone()).as("the plan's zone").isEqualTo(zone.getId());
    }

    private String fullAnswer() {
        model.apply(new PlanSet(envelope(NOW.minusSeconds(86_400)),
                new Rhythm(List.of(TUESDAY, THURSDAY), Optional.of(LocalTime.of(8, 30)), SOFIA)));
        model.apply(finished(EXERCISE, NOW.minusSeconds(3_600), escaped("v1"), caught("v2"), caught("v3"),
                hidden("h1", Verdict.ESCAPED)));
        model.apply(finished(EXERCISE, NOW.minusSeconds(60), caught("v1"), caught("v2"), caught("v3"),
                hidden("h1", Verdict.CAUGHT)));
        model.apply(new LessonViewed(envelope(NOW.minusSeconds(30)), "rest-assured/02-response-bodies/theory-1"));
        return json(model.view(NOW, Optional.of("D:\\kalinka-dev")));
    }

    private void escapedOnceThenCaughtTwice() {
        model.apply(finished(EXERCISE, NOW, escaped("v1"), escaped("v2"), escaped("v3"),
                hidden("h1", Verdict.ESCAPED)));
        model.apply(finished(EXERCISE, NOW, caught("v1"), caught("v2"), caught("v3"), hidden("h1", Verdict.CAUGHT)));
        model.apply(finished(EXERCISE, NOW, caught("v1"), caught("v2"), caught("v3"), hidden("h1", Verdict.CAUGHT)));
    }

    private void practice(ZoneId zone, String... localTimes) {
        for (String localTime : localTimes) {
            model.apply(finished(EXERCISE, at(zone, localTime), caught("v1")));
        }
    }

    private static PlanSet plan(Instant at, ZoneId zone, DayOfWeek... days) {
        return new PlanSet(envelope(at), new Rhythm(List.of(days), Optional.empty(), zone));
    }

    private static Instant at(ZoneId zone, String localTime) {
        return LocalDateTime.parse(localTime).atZone(zone).toInstant();
    }

    private static TestFinished finished(String item, Instant at, BugResult... bugs) {
        return new TestFinished(envelope(at), item, "PASSED", 100, List.of(bugs), null);
    }

    private static Envelope envelope(Instant at) {
        return new Envelope(Event.VERSION, Event.newId(), at, "ide", "test-session");
    }

    private static BugResult caught(String id) {
        return new BugResult(id, Verdict.CAUGHT, false, null, null);
    }

    private static BugResult escaped(String id) {
        return new BugResult(id, Verdict.ESCAPED, false, "The status code says nothing about the body.", null);
    }

    private static BugResult hidden(String id, Verdict verdict) {
        return new BugResult(id, verdict, true, null, null);
    }

    private static String json(ProgressView view) {
        return JSON.writeValueAsString(view);
    }

    private static List<String> schemaErrors(String json) throws IOException {
        String text = Files.readString(RepoRoot.find().resolve("contracts/progress-v1.schema.json"),
                StandardCharsets.UTF_8);
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(text, InputFormat.JSON);
        return schema.validate(json, InputFormat.JSON).stream().map(Object::toString).toList();
    }
}
