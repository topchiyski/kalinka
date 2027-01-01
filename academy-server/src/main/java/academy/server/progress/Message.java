package academy.server.progress;

import java.util.Objects;

/** The body of a refused request: one plain sentence or two for the learner. */
public record Message(String message) {

    public Message {
        Objects.requireNonNull(message, "message");
    }
}
