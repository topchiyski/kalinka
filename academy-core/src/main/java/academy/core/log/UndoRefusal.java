package academy.core.log;

/** Why an undo of a reset was refused. */
public enum UndoRefusal {
    /** The log holds no reset line that names an archive, or there is no log. */
    NO_RESET,
    /** The log holds an event besides its reset line: undo works only while the reset line is the log's one event. */
    NEW_RESULTS,
    /** The archive the reset line names is not in the home's archive folder. */
    ARCHIVE_MISSING,
    /** A writer in another process started a new log while the undo ran; both logs are kept as archives. */
    NEW_RESULT_DURING_UNDO,
    /** Another writer held the log longer than the time budget. */
    LOCKED,
    /** The file system refused a read or a move; the log was put back as it was. */
    REFUSED_BY_FILE_SYSTEM
}
