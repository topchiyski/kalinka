package academy.server.clip;

/** Where the download of the course videos stands. */
public enum DownloadStage {
    /** Every listed video is here, or no clip is listed. */
    COMPLETE,
    /** Videos are missing, and the learner was not asked yet. */
    UNASKED,
    /** Videos are missing, and the learner was asked. */
    WAITING,
    /** Videos are being fetched now. */
    RUNNING,
    /** The last download ended, and videos are still missing. */
    FAILED
}
