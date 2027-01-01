package academy.server.progress;

import java.util.List;
import java.util.Objects;

/**
 * One item of the progress view, and the data of the SSE {@code progress} event. The first six fields are the
 * v0 answer and keep their meaning.
 *
 * @param item         lesson item ID; an old ID that a renamed item lists under {@code aliases} counts for the new one
 * @param attempts     {@code test.finished} events for this item since the last reset
 * @param lastStatus   status of the latest one
 * @param lastBugs its bug verdicts, possibly empty
 * @param lastEventId  its event ID
 * @param lastTs       its timestamp, UTC with milliseconds
 * @param complete     some attempt caught every visible bug (TEST-CONDITION-API-08)
 * @param firstAttempt visible bugs caught by the first attempt only (TEST-CONDITION-API-07)
 */
public record ItemSummary(String item, long attempts, String lastStatus, List<BugView> lastBugs,
                          String lastEventId, String lastTs, boolean complete, Catch firstAttempt) {

    public ItemSummary {
        lastBugs = List.copyOf(lastBugs);
        Objects.requireNonNull(firstAttempt, "firstAttempt");
    }
}
