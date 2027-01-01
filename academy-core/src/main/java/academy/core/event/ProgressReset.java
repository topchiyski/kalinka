package academy.core.event;

import java.util.Optional;

/**
 * {@code progress.reset}: marks the boundary after a reset (technical design 6.3).
 *
 * @param envelope the common fields
 * @param archive  the file name, without a folder, that the earlier log was moved to in the home's archive
 *                 folder; empty when the reset archived nothing
 */
public record ProgressReset(Envelope envelope, Optional<String> archive) implements Event {

    public static final String TYPE = "progress.reset";

    public ProgressReset {
        if (envelope == null) {
            throw new IllegalArgumentException("envelope is required");
        }
        if (archive == null) {
            throw new IllegalArgumentException("archive is required, possibly empty");
        }
        archive.ifPresent(name -> Checks.text(name, "archive"));
    }

    /** A reset that names no archive, as version 1 wrote it before the line carried one. */
    public ProgressReset(Envelope envelope) {
        this(envelope, Optional.empty());
    }

    @Override
    public String type() {
        return TYPE;
    }
}
