package academy.core.log;

/**
 * The log from before the last reset is back in place; the reset log is kept in the archive folder.
 *
 * @param restored the archive file name the log was moved back from
 */
public record UndoRestored(String restored) implements UndoOutcome {

    public UndoRestored {
        if (restored == null || restored.isBlank()) {
            throw new IllegalArgumentException("restored is required");
        }
    }
}
