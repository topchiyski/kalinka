package academy.core.log;

/**
 * The reset did not happen and the log is as it was.
 *
 * @param reason what stood in the way, for one warning
 */
public record ResetRefused(String reason) implements ResetOutcome {

    public ResetRefused {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason is required");
        }
    }
}
