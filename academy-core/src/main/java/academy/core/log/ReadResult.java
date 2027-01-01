package academy.core.log;

import academy.core.event.Event;

import java.util.List;

/**
 * Events read from the log.
 *
 * @param events           valid events, in file order
 * @param nextOffset       byte offset to read from next time; it stops before an incomplete last
 *                         line, so that line is read once it is complete
 * @param unknownTypeLines lines skipped because their {@code type} is unknown (no warning)
 */
public record ReadResult(List<Event> events, long nextOffset, int unknownTypeLines) {

    public ReadResult {
        events = List.copyOf(events);
    }
}
