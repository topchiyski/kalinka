package academy.core.event;

import java.util.List;

/**
 * {@code test.finished}: one run of a lesson test, written by the listener.
 *
 * @param envelope   the common fields
 * @param item       lesson item ID, for example {@code rest-assured/03-collections-and-pagination/exercise-2}
 * @param status     the test's result as the IDE shows it, so {@code FAILED} when a bug escaped
 * @param durationMs run time in milliseconds, 0 or more
 * @param bugs   per-bug verdicts, possibly empty
 * @param error      the failure, or null when there is none (written as {@code "error": null})
 */
public record TestFinished(Envelope envelope, String item, String status, long durationMs,
                           List<BugResult> bugs, ErrorInfo error) implements Event {

    public static final String TYPE = "test.finished";

    public TestFinished {
        if (envelope == null) {
            throw new IllegalArgumentException("envelope is required");
        }
        item = Checks.text(item, "item");
        status = Checks.text(status, "status");
        if (durationMs < 0) {
            throw new IllegalArgumentException("durationMs must not be negative, was " + durationMs);
        }
        if (bugs == null) {
            throw new IllegalArgumentException("bugs is required (use an empty list)");
        }
        bugs = List.copyOf(bugs);
    }

    @Override
    public String type() {
        return TYPE;
    }

    /** This event with another failure. */
    public TestFinished withError(ErrorInfo newError) {
        return new TestFinished(envelope, item, status, durationMs, bugs, newError);
    }

    /** This event with other per-bug verdicts. */
    public TestFinished withBugs(List<BugResult> newBugs) {
        return new TestFinished(envelope, item, status, durationMs, newBugs, error);
    }
}
