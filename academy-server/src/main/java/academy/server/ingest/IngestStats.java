package academy.server.ingest;

/**
 * Counters of the ingestor, published after every run; tests read them.
 *
 * @param runs              completed ingest runs
 * @param linesRead         lines read in total (valid events plus unknown-type lines)
 * @param lastRunLinesRead  lines read by the latest run
 * @param applied           events applied (first time their ID was seen)
 * @param duplicates        events skipped because their ID was already seen
 * @param offset            the byte offset the next run reads from
 * @param rebuilds          times the log was shorter than the offset and was read again from 0
 */
public record IngestStats(long runs, long linesRead, long lastRunLinesRead, long applied, long duplicates,
                          long offset, long rebuilds) {

    static final IngestStats ZERO = new IngestStats(0, 0, 0, 0, 0, 0, 0);
}
