package academy.core.event;

import java.util.UUID;

/**
 * One line of the event log, technical design 6.3. Every event carries the envelope
 * ({@code v}, {@code id}, {@code ts}, {@code source}, {@code session}) and its {@link #type()}.
 */
public sealed interface Event permits TestFinished, LessonViewed, PlanSet, ProgressReset {

    /** The event schema version this code writes and reads. */
    int VERSION = 1;

    /** The fields every event carries. */
    Envelope envelope();

    /** The {@code type} field, for example {@code test.finished}. */
    String type();

    /** The event's ID, from its envelope. */
    default String id() {
        return envelope().id();
    }

    /** A new random event ID. */
    static String newId() {
        return UUID.randomUUID().toString();
    }
}
