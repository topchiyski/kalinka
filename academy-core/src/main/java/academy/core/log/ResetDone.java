package academy.core.log;

import java.util.Optional;

/**
 * The log was reset: it now starts with a {@code progress.reset} line.
 *
 * @param archive the file name in the home's archive folder that holds the earlier log; empty when there was
 *                no log to archive
 */
public record ResetDone(Optional<String> archive) implements ResetOutcome {

    public ResetDone {
        if (archive == null) {
            throw new IllegalArgumentException("archive is required, possibly empty");
        }
    }
}
