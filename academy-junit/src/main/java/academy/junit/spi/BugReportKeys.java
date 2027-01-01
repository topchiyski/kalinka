package academy.junit.spi;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The report-entry contract between the grading engine and {@code AcademyListener}, for engine use only.
 * After the last bug run of a graded test, the engine publishes one entry per planted bug, in catalog order, on the
 * test's own node, and the listener writes them into the {@code bugs} of the lesson's {@code test.finished} event;
 * an entry without {@link #ID} is not a bug entry and is ignored.
 */
public final class BugReportKeys {

    /** Bug ID from the planted-bug catalog. Required. */
    public static final String ID = "academy.bug.id";
    /** CAUGHT, ESCAPED or ERRORED (GRADER-RULE-2 to GRADER-RULE-4). Required. */
    public static final String VERDICT = "academy.bug.verdict";
    /** true or false. Required. */
    public static final String HIDDEN = "academy.bug.hidden";
    /** The hint of a visible bug that escaped. Optional; never sent for a hidden bug. */
    public static final String HINT = "academy.bug.hint";
    /**
     * The assertion message that caught a visible bug (FUNCTIONAL-REQUIREMENT-46). Optional; never sent for a
     * hidden bug.
     */
    public static final String FAILURE = "academy.bug.failure";

    private BugReportKeys() {
    }

    /** One bug's report entry in key order; {@code hint} and {@code failure} may be null. */
    public static Map<String, String> entry(String id, String verdict, boolean hidden, String hint, String failure) {
        Map<String, String> entry = new LinkedHashMap<>();
        entry.put(ID, id);
        entry.put(VERDICT, verdict);
        entry.put(HIDDEN, Boolean.toString(hidden));
        if (hint != null) {
            entry.put(HINT, hint);
        }
        if (failure != null) {
            entry.put(FAILURE, failure);
        }
        return entry;
    }
}
