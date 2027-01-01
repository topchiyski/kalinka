package academy.server.ingest;

import java.util.List;
import java.util.Optional;

/** Read access to the ingested {@code test.finished} events; valid only on the ingest thread. */
public interface History {

    /**
     * Every delivery after the one with {@code eventId}, in order; empty list when it is the
     * latest. Empty optional when no ingested {@code test.finished} has that ID.
     */
    Optional<List<Delivery>> after(String eventId);
}
