package academy.server.ingest;

/**
 * One ingested {@code test.finished}, ready for the live stream.
 * It holds the event and its item's summary right after the event was applied, both as JSON,
 * and is kept in order for Last-Event-ID replay.
 *
 * @param eventId     sent as the SSE event id, which a client returns as Last-Event-ID
 * @param eventJson   the event as one JSON object
 * @param summaryJson the item's summary after this event
 */
public record Delivery(String eventId, String eventJson, String summaryJson) {
}
