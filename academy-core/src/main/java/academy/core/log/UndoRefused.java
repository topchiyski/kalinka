package academy.core.log;

import java.util.Optional;

/**
 * The undo did not happen. No event is lost: every file stays in the home.
 *
 * @param refusal why
 * @param archive the archive file name that holds the earlier results, when the reset line names one
 */
public record UndoRefused(UndoRefusal refusal, Optional<String> archive) implements UndoOutcome {

    public UndoRefused {
        if (refusal == null) {
            throw new IllegalArgumentException("refusal is required");
        }
        if (archive == null) {
            throw new IllegalArgumentException("archive is required, possibly empty");
        }
    }
}
