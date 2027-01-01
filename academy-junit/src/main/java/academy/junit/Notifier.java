package academy.junit;

import java.time.Duration;

/** Tells the server that a new event is in the log (the fast path of D5; the file stays durable). */
interface Notifier { // a seam for tests: AcademyListenerTest records notifications and breaks them through it

    /** Sends the hint for one written event without blocking the test thread. */
    void notify(String eventId);

    /** Waits at most {@code max} for hints still in flight. */
    void awaitInFlight(Duration max);
}
