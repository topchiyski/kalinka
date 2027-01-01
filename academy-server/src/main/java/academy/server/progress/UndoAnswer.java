package academy.server.progress;

import java.util.Objects;

/**
 * The answer to an undo of a reset.
 *
 * @param restored the archive file that was moved back in place, by name only
 */
public record UndoAnswer(String restored) {

    public UndoAnswer {
        Objects.requireNonNull(restored, "restored");
    }
}
