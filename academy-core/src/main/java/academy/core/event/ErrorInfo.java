package academy.core.event;

import java.util.Objects;

/**
 * The {@code error} object of a {@code test.finished} event. {@code EventLog} redacts and
 * truncates the message before it is written.
 */
public record ErrorInfo(String message) {

    public ErrorInfo {
        Objects.requireNonNull(message, "message");
    }
}
