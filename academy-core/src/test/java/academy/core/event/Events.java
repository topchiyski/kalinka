package academy.core.event;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/** Sample events of every type for academy-core tests. */
public final class Events {

    private Events() {
    }

    public static Envelope envelope(String source) {
        return new Envelope(1, Event.newId(), Instant.parse("2026-11-16T10:15:02.123Z"), source, "session-" + source);
    }

    public static TestFinished testFinished() {
        return new TestFinished(envelope("ide"), "rest-assured/03-collections-and-pagination/exercise-2", "PASSED", 412,
                List.of(new BugResult("bug-pagination-off-by-one", Verdict.CAUGHT, false, null, null),
                        new BugResult("bug-404-returns-200", Verdict.ESCAPED, false, "Check the status code on unknown IDs",
                                null),
                        new BugResult("bug-hidden", Verdict.ERRORED, true, null, null)),
                null);
    }

    public static TestFinished failedWithError(String message) {
        return new TestFinished(envelope("maven"), "rest-assured/01-first-request/exercise-1", "FAILED", 0, List.of(),
                new ErrorInfo(message));
    }

    public static LessonViewed lessonViewed(String item) {
        return new LessonViewed(envelope("server"), item);
    }

    public static PlanSet planSet() {
        return new PlanSet(envelope("server"));
    }

    /** Tuesday and Thursday at 08:30 in Sofia, the plan of the design's own example. */
    public static PlanSet weeklyPlan() {
        return new PlanSet(envelope("server"), new Rhythm(List.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
                Optional.of(LocalTime.of(8, 30)), ZoneId.of("Europe/Sofia")));
    }

    /** A plan with no days and no time: it clears the plan. */
    public static PlanSet clearedPlan() {
        return new PlanSet(envelope("server"), new Rhythm(List.of(), Optional.empty(), ZoneId.of("America/Los_Angeles")));
    }

    public static ProgressReset progressReset() {
        return new ProgressReset(envelope("server"));
    }

    public static ProgressReset resetWithArchive(String archive) {
        return new ProgressReset(envelope("server"), Optional.of(archive));
    }

    /** One event of each of the four types, the first with no error. */
    public static List<Event> oneOfEachType() {
        return List.of(testFinished(), lessonViewed("rest-assured/03-collections-and-pagination/theory-1"), planSet(),
                progressReset());
    }
}
