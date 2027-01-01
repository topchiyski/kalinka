package academy.server.progress;

import academy.core.event.Envelope;
import academy.core.event.PlanSet;
import academy.core.event.Rhythm;
import academy.core.home.AcademyHome;
import academy.core.log.AppendResult;
import academy.core.log.EventLog;
import academy.core.log.LogArchive;
import academy.core.log.ResetOutcome;
import academy.core.log.UndoOutcome;
import academy.core.redact.Redactor;
import academy.server.ingest.Ingestor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * The server's only way to change the event log (TEST-CONDITION-ARCHITECTURE-07): academy-core's log package does the
 * writing. A reset and its undo run on the ingest thread and are read back at once; a stored plan is ingested by the
 * next run.
 */
@Component
public class ProgressLog {

    private static final String SOURCE = "server";
    // Room for the log's lock budget and a rebuild of a long log.
    private static final Duration CHANGE_LIMIT = Duration.ofSeconds(30);
    private static final Logger LOG = LoggerFactory.getLogger(ProgressLog.class);

    private final Ingestor ingestor;
    private final EventLog log;
    private final LogArchive archive;
    private final String session = UUID.randomUUID().toString();

    public ProgressLog(AcademyHome home, Ingestor ingestor) {
        this.ingestor = ingestor;
        this.log = new EventLog(home.path(), EventLog.DEFAULT_LOCK_BUDGET, LOG::warn, Redactor.forCurrentUser());
        this.archive = new LogArchive(log);
    }

    /** Moves the log to the archive and starts a new one with a {@code progress.reset} line. */
    public ResetOutcome reset() {
        return ingestor.changeLog(() -> archive.reset(Envelope.now(SOURCE, session)), CHANGE_LIMIT);
    }

    /** Moves the archive that the last reset made back in place, if the reset line is the log's one event. */
    public UndoOutcome undoReset() {
        return ingestor.changeLog(archive::undoReset, CHANGE_LIMIT);
    }

    /** Appends a {@code plan.set} line; an empty list of days clears the plan. */
    public AppendResult setPlan(Rhythm rhythm) {
        AppendResult appended = log.append(new PlanSet(Envelope.now(SOURCE, session), rhythm));
        ingestor.requestRun();
        return appended;
    }
}
