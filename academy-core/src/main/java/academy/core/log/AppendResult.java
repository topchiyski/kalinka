package academy.core.log;

/** What {@link EventLog#append} did. Only WRITTEN means the event is in the log. */
public enum AppendResult {
    /** The line is in the file. */
    WRITTEN,
    /** Another writer held the lock longer than the time budget; one warning was printed. */
    LOCK_TIMEOUT,
    /** The file or its folder could not be written; one warning was printed. */
    IO_ERROR
}
