package academy.core.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The line format of technical design 6.3 and the model's own checks. */
class EventJsonTest {

    static final String ENVELOPE = "\"v\":1,\"id\":\"e1\",\"ts\":\"2026-11-16T10:15:02.123Z\"";

    @Test
    void testFinishedIsWrittenInTheDesignOrderWithErrorNull() {
        TestFinished event = new TestFinished(new Envelope(1, "e1", Instant.parse("2026-11-16T10:15:02.123Z"), "ide", "s1"),
                "rest-assured/03-collections-and-pagination/exercise-2", "PASSED", 412,
                List.of(new BugResult("bug-a", Verdict.CAUGHT, false, null, null),
                        new BugResult("bug-b", Verdict.ESCAPED, false, "Check it", null)),
                null);

        assertThat(EventJson.write(event)).isEqualTo("{" + ENVELOPE + ",\"type\":\"test.finished\",\"source\":\"ide\","
                + "\"session\":\"s1\",\"item\":\"rest-assured/03-collections-and-pagination/exercise-2\","
                + "\"status\":\"PASSED\",\"durationMs\":412,"
                + "\"bugs\":[{\"id\":\"bug-a\",\"verdict\":\"CAUGHT\",\"hidden\":false},"
                + "{\"id\":\"bug-b\",\"verdict\":\"ESCAPED\",\"hidden\":false,\"hint\":\"Check it\"}],\"error\":null}");
    }

    @Test
    void otherTypesWriteOnlyTheirFields() {
        Envelope envelope = new Envelope(1, "e1", Instant.parse("2026-11-16T10:15:02.123Z"), "server", "s2");
        String tail = ",\"source\":\"server\",\"session\":\"s2\"";

        assertThat(EventJson.write(new LessonViewed(envelope, "rest-assured/03-collections-and-pagination/theory-1")))
                .isEqualTo("{" + ENVELOPE + ",\"type\":\"lesson.viewed\"" + tail
                        + ",\"item\":\"rest-assured/03-collections-and-pagination/theory-1\"}");
        assertThat(EventJson.write(new PlanSet(envelope)))
                .isEqualTo("{" + ENVELOPE + ",\"type\":\"plan.set\"" + tail + "}");
        assertThat(EventJson.write(new ProgressReset(envelope)))
                .isEqualTo("{" + ENVELOPE + ",\"type\":\"progress.reset\"" + tail + "}");
    }

    @Test
    void tsAlwaysHasMillisecondsInUtc() {
        Envelope whole = new Envelope(1, "e1", Instant.parse("2026-11-16T10:15:02Z"), "ide", "s");
        Envelope fine = new Envelope(1, "e1", Instant.parse("2026-11-16T10:15:02.123456789Z"), "ide", "s");

        assertThat(EventJson.write(new PlanSet(whole))).contains("\"ts\":\"2026-11-16T10:15:02.000Z\"");
        assertThat(EventJson.write(new PlanSet(fine))).contains("\"ts\":\"2026-11-16T10:15:02.123Z\"");
        assertThat(fine.ts()).isEqualTo(Instant.parse("2026-11-16T10:15:02.123Z"));
    }

    @Test
    void anErrorIsWrittenAsAnObject() {
        assertThat(EventJson.write(Events.failedWithError("boom"))).endsWith(",\"bugs\":[],\"error\":{\"message\":\"boom\"}}");
    }

    @Test
    void newIdIsARandomUuid() {
        String id = Event.newId();

        assertThat(id).matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
        assertThat(Event.newId()).isNotEqualTo(id);
        PlanSet event = Events.planSet();
        assertThat(event.id()).isEqualTo(event.envelope().id());
    }

    @Test
    void envelopeNowUsesVersionOneANewIdAndTheCurrentTime() {
        Instant before = Instant.now().minusMillis(1);
        Envelope envelope = Envelope.now("ide", "s");

        assertThat(envelope.version()).isEqualTo(1);
        assertThat(envelope.id()).hasSize(36);
        assertThat(envelope.ts()).isBetween(before, Instant.now().plusMillis(1));
        assertThat(envelope.source()).isEqualTo("ide");
        assertThat(envelope.session()).isEqualTo("s");
    }

    @Test
    void aHiddenBugWithAHintIsRejectedWhenBuilt() {
        assertThatThrownBy(() -> new BugResult("bug-x", Verdict.ESCAPED, true, "a hint", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("GRADER-RULE-5")
                .hasMessageContaining("bug-x");
        assertThat(new BugResult("bug-x", Verdict.ESCAPED, true, null, null).hint()).isNull();
        assertThat(new BugResult("bug-y", Verdict.ESCAPED, false, "ok", null).hint()).isEqualTo("ok");
    }

    @Test
    void aCaughtBugsFailureMessageIsWrittenAfterItsOtherFieldsAndReadBack() {
        TestFinished event = new TestFinished(new Envelope(1, "e1", Instant.parse("2026-11-16T10:15:02.123Z"), "ide", "s1"),
                "rest-assured/03-collections-and-pagination/exercise-2", "PASSED", 412,
                List.of(new BugResult("bug-a", Verdict.CAUGHT, false, null, "expected: <404> but was: <200>")),
                null);

        String line = EventJson.write(event);

        assertThat(line).contains("\"bugs\":[{\"id\":\"bug-a\",\"verdict\":\"CAUGHT\",\"hidden\":false,"
                + "\"failure\":\"expected: <404> but was: <200>\"}]");
        assertThat(EventJson.parse(line)).isEqualTo(new EventJson.Parsed.Valid(event));
    }

    @Test
    void aHiddenBugWithAFailureMessageIsRejectedWhenBuilt() {
        assertThatThrownBy(() -> new BugResult("bug-x", Verdict.CAUGHT, true, null, "a message"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("FUNCTIONAL-REQUIREMENT-46")
                .hasMessageContaining("bug-x");
        assertThat(new BugResult("bug-y", Verdict.CAUGHT, false, null, "ok").failure()).isEqualTo("ok");
    }

    @Test
    void recordsRejectMissingFields() {
        Envelope envelope = Events.envelope("ide");
        assertThatThrownBy(() -> new Envelope(0, "id", Instant.now(), "ide", "s")).hasMessageContaining("v must be");
        assertThatThrownBy(() -> new Envelope(1, " ", Instant.now(), "ide", "s")).hasMessageContaining("id");
        assertThatThrownBy(() -> new Envelope(1, "id", null, "ide", "s")).hasMessageContaining("ts");
        assertThatThrownBy(() -> new Envelope(1, "id", Instant.now(), "", "s")).hasMessageContaining("source");
        assertThatThrownBy(() -> new Envelope(1, "id", Instant.now(), "ide", null)).hasMessageContaining("session");
        assertThatThrownBy(() -> new TestFinished(null, "i", "PASSED", 1, List.of(), null)).hasMessageContaining("envelope");
        assertThatThrownBy(() -> new TestFinished(envelope, "", "PASSED", 1, List.of(), null))
                .hasMessageContaining("item");
        assertThatThrownBy(() -> new TestFinished(envelope, "i", "", 1, List.of(), null))
                .hasMessageContaining("status");
        assertThatThrownBy(() -> new TestFinished(envelope, "i", "PASSED", -1, List.of(), null))
                .hasMessageContaining("durationMs");
        assertThatThrownBy(() -> new TestFinished(envelope, "i", "PASSED", 1, null, null))
                .hasMessageContaining("bugs");
        assertThatThrownBy(() -> new LessonViewed(null, "i")).hasMessageContaining("envelope");
        assertThatThrownBy(() -> new LessonViewed(envelope, null)).hasMessageContaining("item");
        assertThatThrownBy(() -> new PlanSet(null)).hasMessageContaining("envelope");
        assertThatThrownBy(() -> new ProgressReset(null)).hasMessageContaining("envelope");
        assertThatThrownBy(() -> new BugResult(null, Verdict.CAUGHT, false, null, null)).hasMessageContaining("bug id");
        assertThatThrownBy(() -> new BugResult("v", null, false, null, null)).hasMessageContaining("verdict");
        assertThatThrownBy(() -> new ErrorInfo(null)).isInstanceOf(NullPointerException.class);
        assertThat(new TestFinished(envelope, "i", "PASSED", 0, List.of(), null).durationMs()).isZero();
    }

    @Test
    void bugsAreCopiedAndWithErrorKeepsTheOtherFields() {
        List<BugResult> bugs = new java.util.ArrayList<>(List.of(new BugResult("a", Verdict.CAUGHT, false, null, null)));
        TestFinished event = new TestFinished(Events.envelope("ide"), "i", "PASSED", 5, bugs, null);
        bugs.clear();

        TestFinished changed = event.withError(new ErrorInfo("x"));

        assertThat(event.bugs()).hasSize(1);
        assertThat(changed).isEqualTo(new TestFinished(event.envelope(), "i", "PASSED", 5, event.bugs(), new ErrorInfo("x")));
    }

    @Test
    void typeNamesAreTheDesignNames() {
        assertThat(Events.oneOfEachType()).extracting(Event::type)
                .containsExactly("test.finished", "lesson.viewed", "plan.set", "progress.reset");
    }

    @Test
    void parseReturnsWhatWasWrong() {
        assertThat(EventJson.parse("{\"v\":1,")).isEqualTo(new EventJson.Parsed.Corrupt("not valid JSON"));
        assertThat(EventJson.parse("[1,2]")).isEqualTo(new EventJson.Parsed.Corrupt("not a JSON object"));
        assertThat(EventJson.parse("{\"v\":1} {\"v\":1}")).isEqualTo(new EventJson.Parsed.Corrupt("not valid JSON"));
        assertThat(EventJson.parse("{\"id\":\"x\"}")).isEqualTo(new EventJson.Parsed.Corrupt("missing or non-integer v"));
        assertThat(EventJson.parse("{\"v\":\"1\"}")).isEqualTo(new EventJson.Parsed.Corrupt("missing or non-integer v"));
        assertThat(EventJson.parse("{\"v\":1.5}")).isEqualTo(new EventJson.Parsed.Corrupt("missing or non-integer v"));
        assertThat(EventJson.parse("{\"v\":0,\"type\":\"plan.set\"}")).isEqualTo(new EventJson.Parsed.Corrupt("v must be 1, was 0"));
        assertThat(EventJson.parse("{\"v\":2,\"type\":\"plan.set\"}")).isEqualTo(new EventJson.Parsed.UnsupportedVersion(2));
        assertThat(EventJson.parse("{\"v\":99999999999999999999999}")).isEqualTo(new EventJson.Parsed.UnsupportedVersion(Long.MAX_VALUE));
        assertThat(EventJson.parse("{\"v\":1}")).isEqualTo(new EventJson.Parsed.Corrupt("missing type"));
        assertThat(EventJson.parse("{\"v\":1,\"type\":\"badge.awarded\"}")).isEqualTo(new EventJson.Parsed.UnknownType("badge.awarded"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"v\":1,\"type\":\"plan.set\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"source\":\"s\",\"session\":\"s\"}",
            "{\"v\":1,\"id\":\"\",\"type\":\"plan.set\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"source\":\"s\",\"session\":\"s\"}",
            "{\"v\":1,\"id\":7,\"type\":\"plan.set\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"source\":\"s\",\"session\":\"s\"}",
            "{\"v\":1,\"id\":\"x\",\"type\":\"plan.set\",\"ts\":\"yesterday\",\"source\":\"s\",\"session\":\"s\"}",
            "{\"v\":1,\"id\":\"x\",\"type\":\"plan.set\",\"source\":\"s\",\"session\":\"s\"}",
            "{\"v\":1,\"id\":\"x\",\"type\":\"plan.set\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"session\":\"s\"}",
            "{\"v\":1,\"id\":\"x\",\"type\":\"plan.set\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"source\":\"s\"}",
            "{\"v\":1,\"id\":\"x\",\"type\":\"lesson.viewed\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"source\":\"s\",\"session\":\"s\"}",
    })
    void aMissingOrWrongEnvelopeOrItemFieldIsCorrupt(String line) {
        assertThat(EventJson.parse(line)).isInstanceOf(EventJson.Parsed.Corrupt.class);
    }

    static final String TEST_FINISHED = "{\"v\":1,\"id\":\"x\",\"type\":\"test.finished\","
            + "\"ts\":\"2026-11-16T10:15:02.123Z\",\"source\":\"s\",\"session\":\"s\"";

    @ParameterizedTest
    @ValueSource(strings = {
            ",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[],\"error\":null}",
            ",\"item\":\"i\",\"durationMs\":1,\"bugs\":[],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"bugs\":[],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":\"1\",\"bugs\":[],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1.5,\"bugs\":[],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":-1,\"bugs\":[],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":{},\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[7],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[{\"id\":\"a\",\"verdict\":\"CAUGHT\"}],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[{\"id\":\"a\",\"verdict\":\"CAUGHT\",\"hidden\":\"no\"}],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[{\"id\":\"a\",\"verdict\":\"MISSED\",\"hidden\":false}],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[{\"verdict\":\"CAUGHT\",\"hidden\":false}],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[{\"id\":\"a\",\"verdict\":\"ESCAPED\",\"hidden\":true,\"hint\":\"h\"}],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[{\"id\":\"a\",\"verdict\":\"ESCAPED\",\"hidden\":false,\"hint\":5}],\"error\":null}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[],\"error\":\"boom\"}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[],\"error\":{}}",
            ",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[],\"error\":{\"message\":3}}",
    })
    void aMissingOrWrongTestFinishedFieldIsCorrupt(String rest) {
        assertThat(EventJson.parse(TEST_FINISHED +rest)).isInstanceOf(EventJson.Parsed.Corrupt.class);
    }

    @Test
    void corruptReasonsNameTheField() {
        assertThat(EventJson.parse(TEST_FINISHED +",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[{\"id\":\"a\",\"verdict\":\"MISSED\",\"hidden\":false}],\"error\":null}"))
                .isEqualTo(new EventJson.Parsed.Corrupt("unknown verdict MISSED"));
        assertThat(EventJson.parse(TEST_FINISHED +",\"status\":\"PASSED\",\"durationMs\":1,\"bugs\":[],\"error\":null}"))
                .isEqualTo(new EventJson.Parsed.Corrupt("missing item"));
        assertThat(EventJson.parse("{\"v\":1,\"id\":\"x\",\"type\":\"plan.set\",\"ts\":\"yesterday\",\"source\":\"s\",\"session\":\"s\"}"))
                .isEqualTo(new EventJson.Parsed.Corrupt("ts is not an ISO-8601 instant: yesterday"));
    }

    @Test
    void absentHintAndErrorAndNullHintReadAsNull() {
        EventJson.Parsed parsed = EventJson.parse(TEST_FINISHED +",\"item\":\"i\",\"status\":\"PASSED\",\"durationMs\":1,"
                + "\"bugs\":[{\"id\":\"a\",\"verdict\":\"CAUGHT\",\"hidden\":false,\"hint\":null}]}");

        TestFinished event = (TestFinished) ((EventJson.Parsed.Valid) parsed).event();
        assertThat(event.error()).isNull();
        assertThat(event.bugs().getFirst().hint()).isNull();
    }

    @Test
    void unknownFieldsAreIgnored() {
        EventJson.Parsed parsed = EventJson.parse("{\"v\":1,\"id\":\"x\",\"type\":\"plan.set\",\"ts\":\"2026-11-16T10:15:02.123Z\","
                + "\"source\":\"s\",\"session\":\"s\",\"weeklyMinutes\":90,\"nested\":{\"a\":[1]}}");

        assertThat(parsed).isEqualTo(new EventJson.Parsed.Valid(
                new PlanSet(new Envelope(1, "x", Instant.parse("2026-11-16T10:15:02.123Z"), "s", "s"))));
    }

    static final String PLAN = "{\"v\":1,\"id\":\"x\",\"type\":\"plan.set\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"source\":\"s\",\"session\":\"s\"";

    @Test
    void aPlanIsWrittenWithItsDaysTimeAndZoneAfterTheEnvelope() {
        Envelope envelope = new Envelope(1, "e1", Instant.parse("2026-11-16T10:15:02.123Z"), "server", "s2");
        PlanSet plan = new PlanSet(envelope, new Rhythm(List.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
                Optional.of(LocalTime.of(8, 30)), ZoneId.of("Europe/Sofia")));

        String line = EventJson.write(plan);

        assertThat(line).isEqualTo("{" + ENVELOPE + ",\"type\":\"plan.set\",\"source\":\"server\",\"session\":\"s2\","
                + "\"days\":[\"TUESDAY\",\"THURSDAY\"],\"time\":\"08:30\",\"zone\":\"Europe/Sofia\"}");
        assertThat(EventJson.parse(line)).isEqualTo(new EventJson.Parsed.Valid(plan));
    }

    @Test
    void aPlanWithoutATimeLeavesTheTimeOut() {
        PlanSet cleared = Events.clearedPlan();

        String line = EventJson.write(cleared);

        assertThat(line).endsWith(",\"days\":[],\"zone\":\"America/Los_Angeles\"}").doesNotContain("\"time\"");
        assertThat(EventJson.parse(line)).isEqualTo(new EventJson.Parsed.Valid(cleared));
    }

    @Test
    void aResetWritesTheNameOfItsArchiveLast() {
        ProgressReset reset = new ProgressReset(new Envelope(1, "e1", Instant.parse("2026-11-16T10:15:02.123Z"), "server", "s2"),
                Optional.of("events-2026-11-16T10-15-02.123Z.jsonl"));

        String line = EventJson.write(reset);

        assertThat(line).isEqualTo("{" + ENVELOPE + ",\"type\":\"progress.reset\",\"source\":\"server\",\"session\":\"s2\","
                + "\"archive\":\"events-2026-11-16T10-15-02.123Z.jsonl\"}");
        assertThat(EventJson.parse(line)).isEqualTo(new EventJson.Parsed.Valid(reset));
    }

    @Test
    void aResetWhoseArchiveIsNotTextReadsAsAResetThatNamesNoArchive() {
        EventJson.Parsed parsed = EventJson.parse(
                "{\"v\":1,\"id\":\"x\",\"type\":\"progress.reset\",\"ts\":\"2026-11-16T10:15:02.123Z\",\"source\":\"s\","
                        + "\"session\":\"s\",\"archive\":7}");

        assertThat(parsed).isEqualTo(new EventJson.Parsed.Valid(
                new ProgressReset(new Envelope(1, "x", Instant.parse("2026-11-16T10:15:02.123Z"), "s", "s"))));
    }

    @Test
    void aPlanLineWithTheEnvelopeOnlyReadsAsNoPlan() {
        PlanSet plan = (PlanSet) ((EventJson.Parsed.Valid) EventJson.parse(PLAN + "}")).event();

        assertThat(plan.plan()).isEqualTo(new NoPlan(NoPlan.ENVELOPE_ONLY));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            ",\"days\":[\"TUESDAY\",\"FUNDAY\"],\"zone\":\"Europe/Sofia\"}|FUNDAY",
            ",\"days\":[\"TUESDAY\",\"TUESDAY\"],\"zone\":\"Europe/Sofia\"}|TUESDAY is listed twice",
            ",\"days\":[\"TUESDAY\",3],\"zone\":\"Europe/Sofia\"}|3",
            ",\"days\":\"TUESDAY\",\"zone\":\"Europe/Sofia\"}|days",
            ",\"zone\":\"Europe/Sofia\"}|days",
            ",\"days\":[\"TUESDAY\"],\"time\":\"8:30\",\"zone\":\"Europe/Sofia\"}|8:30",
            ",\"days\":[\"TUESDAY\"],\"time\":\"24:00\",\"zone\":\"Europe/Sofia\"}|24:00",
            ",\"days\":[\"TUESDAY\"],\"time\":830,\"zone\":\"Europe/Sofia\"}|time",
            ",\"days\":[\"TUESDAY\"],\"zone\":\"Mars/Base\"}|Mars/Base",
            ",\"days\":[\"TUESDAY\"],\"zone\":\"\"}|zone",
            ",\"days\":[\"TUESDAY\"],\"zone\":5}|zone",
            ",\"days\":[\"TUESDAY\"]}|zone",
            ",\"time\":\"08:30\"}|days",
    })
    void aPlanThisVersionCannotReadIsNoPlanWithAReasonNeverACorruptLine(String restAndReason) {
        String[] parts = restAndReason.split("\\|");

        EventJson.Parsed parsed = EventJson.parse(PLAN + parts[0]);

        assertThat(parsed).isInstanceOf(EventJson.Parsed.Valid.class);
        WeeklyPlan plan = ((PlanSet) ((EventJson.Parsed.Valid) parsed).event()).plan();
        assertThat(plan).isInstanceOf(NoPlan.class);
        assertThat(((NoPlan) plan).reason()).as("the reason names what was wrong").contains(parts[1]);
        assertThat(EventJson.write(((EventJson.Parsed.Valid) parsed).event())).as("no plan writes the envelope only")
                .isEqualTo(PLAN.replace("\"type\":\"plan.set\",\"ts\":\"2026-11-16T10:15:02.123Z\"",
                        "\"ts\":\"2026-11-16T10:15:02.123Z\",\"type\":\"plan.set\"") + "}");
    }

    @Test
    void aRhythmRefusesADayListedTwice() {
        List<DayOfWeek> days = List.of(DayOfWeek.MONDAY, DayOfWeek.MONDAY);

        assertThatThrownBy(() -> new Rhythm(days, Optional.empty(), ZoneId.of("Europe/Sofia")))
                .as("a repeated day is refused with a message that names it")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("MONDAY is listed twice");
    }

    @Test
    void aRhythmRefusesAMissingPartAndNamesIt() {
        ZoneId sofia = ZoneId.of("Europe/Sofia");

        assertThatThrownBy(() -> new Rhythm(null, Optional.empty(), sofia)).as("no days").hasMessageContaining("days");
        assertThatThrownBy(() -> new Rhythm(List.of(), null, sofia)).as("no time").hasMessageContaining("time");
        assertThatThrownBy(() -> new Rhythm(List.of(), Optional.empty(), null)).as("no zone")
                .hasMessageContaining("zone");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Z", "+02:00", "UTC+2"})
    void aRhythmRefusesAnOffsetAsItsZone(String offset) {
        ZoneId zone = ZoneId.of(offset);

        assertThatThrownBy(() -> new Rhythm(List.of(), Optional.empty(), zone))
                .as("an offset is not a zone the event log reads back").hasMessageContaining(zone.getId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Europe/Sofia", "America/Los_Angeles", "UTC"})
    void aRegionNameIsAZoneAPlanMayName(String name) {
        assertThat(Rhythm.zoneNamed(name)).as(name).contains(ZoneId.of(name));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Z", "+02:00", "UTC+2", "Mars/Olympus", "", "europe/sofia"})
    void anOffsetOrAnUnknownNameIsNoZoneAPlanMayName(String name) {
        assertThat(Rhythm.zoneNamed(name)).as("\"" + name + "\"").isEmpty();
    }

    @Test
    void aPlanSetRefusesAMissingPlan() {
        assertThatThrownBy(() -> new PlanSet(Events.envelope("server"), null))
                .as("a plan.set always carries a plan, NoPlan when it set none").hasMessageContaining("plan");
    }

    @Test
    void aResetRefusesAMissingOrBlankArchiveName() {
        Envelope envelope = Events.envelope("server");

        assertThatThrownBy(() -> new ProgressReset(envelope, null)).as("a missing Optional")
                .hasMessageContaining("archive");
        assertThatThrownBy(() -> new ProgressReset(envelope, Optional.of(" "))).as("a blank name")
                .hasMessageContaining("archive");
    }

    @Test
    void noPlanRefusesABlankReason() {
        assertThatThrownBy(() -> new NoPlan(" ")).as("no plan always says why").hasMessageContaining("reason");
    }

    @Test
    void aRhythmKeepsItsTimeToTheMinute() {
        Rhythm rhythm = new Rhythm(List.of(DayOfWeek.FRIDAY), Optional.of(LocalTime.of(7, 45, 30)),
                ZoneId.of("Europe/Sofia"));

        assertThat(rhythm.time()).as("seconds are dropped").contains(LocalTime.of(7, 45));
    }

    @Test
    void aRhythmKeepsItsOwnCopyOfTheDays() {
        List<DayOfWeek> days = new java.util.ArrayList<>(List.of(DayOfWeek.FRIDAY));

        Rhythm rhythm = new Rhythm(days, Optional.empty(), ZoneId.of("Europe/Sofia"));
        days.clear();

        assertThat(rhythm.days()).as("a change to the caller's list does not reach the rhythm")
                .containsExactly(DayOfWeek.FRIDAY);
    }

    @Test
    void knownTypes() {
        assertThat(List.of("test.finished", "lesson.viewed", "plan.set", "progress.reset")).allMatch(EventJson::isKnown);
        assertThat(EventJson.isKnown("fixture.header")).isFalse();
    }
}
