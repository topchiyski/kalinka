package academy.core.event;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Fields every event carries. {@code ts} is kept to milliseconds, because that is what the log
 * stores, so an event equals itself after a write and a read.
 *
 * @param version schema version, written as {@code v}; 1 for everything this code writes
 * @param id      unique event ID, see {@link Event#newId()}
 * @param ts      when the event happened, UTC
 * @param source  who wrote it, for example {@code ide}, {@code maven} or {@code server}
 * @param session one test JVM run or one server run
 */
public record Envelope(int version, String id, Instant ts, String source, String session) {

    public Envelope {
        if (version < 1) {
            throw new IllegalArgumentException("v must be 1 or higher, was " + version);
        }
        id = Checks.text(id, "id");
        if (ts == null) {
            throw new IllegalArgumentException("ts is required");
        }
        ts = ts.truncatedTo(ChronoUnit.MILLIS);
        source = Checks.text(source, "source");
        session = Checks.text(session, "session");
    }

    /** A version 1 envelope with a new ID and the current time. */
    public static Envelope now(String source, String session) {
        return new Envelope(Event.VERSION, Event.newId(), Instant.now(), source, session);
    }
}
