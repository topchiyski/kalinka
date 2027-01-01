package academy.core.event;

/**
 * One planted bug inside a {@code test.finished} event.
 *
 * @param id      bug ID from the planted-bug catalog
 * @param verdict CAUGHT, ESCAPED or ERRORED
 * @param hidden  graded and recorded, but kept out of the learner's view (GRADER-RULE-5)
 * @param hint    the bug's hint, or null; a hidden bug never carries one (GRADER-RULE-5)
 * @param failure the assertion message that caught the bug, or null; a hidden bug never
 *                carries one (FUNCTIONAL-REQUIREMENT-46)
 */
public record BugResult(String id, Verdict verdict, boolean hidden, String hint, String failure) {

    public BugResult {
        id = Checks.text(id, "bug id");
        if (verdict == null) {
            throw new IllegalArgumentException("verdict is required for bug " + id);
        }
        if (hidden && hint != null) {
            throw new IllegalArgumentException("GRADER-RULE-5: hidden bug " + id + " must not carry a hint");
        }
        if (hidden && failure != null) {
            throw new IllegalArgumentException("FUNCTIONAL-REQUIREMENT-46: hidden bug " + id
                    + " must not carry a failure message");
        }
    }

    /** This result with the assertion message that caught the bug. */
    public BugResult withFailure(String newFailure) {
        return new BugResult(id, verdict, hidden, hint, newFailure);
    }
}
