package academy.server.ingest;

/** Told about ingested events; always called on the ingest thread, in log order. */
public interface IngestListener {

    /** A {@code test.finished} was applied to the read model. */
    void delivered(Delivery delivery);

    /** The read model was reset or rebuilt; clients should refetch the progress view. */
    void resync();
}
