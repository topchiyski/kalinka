package academy.server.progress;

import academy.core.log.ResetDone;
import academy.core.log.ResetRefused;
import academy.core.log.UndoRefusal;
import academy.core.log.UndoRefused;
import academy.core.log.UndoRestored;
import academy.core.redact.Redactor;
import academy.server.ingest.Ingestor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /api/progress}, the read model, and {@code POST /api/progress/reset} and {@code /undo-reset}. A reset
 * archives the log and an undo right after it puts it back; nothing is ever deleted.
 */
@RestController
public class ProgressController {

    private static final Logger LOG = LoggerFactory.getLogger(ProgressController.class);
    private static final Redactor REDACTOR = Redactor.forCurrentUser();

    private final Ingestor ingestor;
    private final ProgressLog progressLog;

    public ProgressController(Ingestor ingestor, ProgressLog progressLog) {
        this.ingestor = ingestor;
        this.progressLog = progressLog;
    }

    /** The read model as of the last ingest run. */
    @GetMapping("/api/progress")
    public ProgressView progress() {
        return ingestor.progress();
    }

    /** 200 with the archive's file name, or 503 when the log could not be moved; nothing changed then. */
    @PostMapping("/api/progress/reset")
    public ResponseEntity<?> reset() {
        return switch (progressLog.reset()) {
            case ResetDone done -> ResponseEntity.ok(new ResetAnswer(done.archive()));
            case ResetRefused refused -> {
                LOG.warn("reset refused: {}", REDACTOR.redact(refused.reason()));
                yield ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(new Message(ProgressMessages.RESET_REFUSED));
            }
        };
    }

    /**
     * 200 with the restored archive's file name; 409 when there is no reset to undo or the log holds a result besides
     * the reset line; 503 when another program holds the log. A refused undo changes nothing.
     */
    @PostMapping("/api/progress/undo-reset")
    public ResponseEntity<?> undoReset() {
        return switch (progressLog.undoReset()) {
            case UndoRestored restored -> ResponseEntity.ok(new UndoAnswer(restored.restored()));
            case UndoRefused refused -> {
                LOG.info("undo of the reset refused: {} {}", refused.refusal(),
                        REDACTOR.redact(refused.archive().orElse("")));
                yield ResponseEntity.status(status(refused.refusal()))
                        .body(new Message(ProgressMessages.undoRefused(refused.refusal(), refused.archive())));
            }
        };
    }

    private static HttpStatus status(UndoRefusal refusal) {
        return switch (refusal) {
            case NO_RESET, NEW_RESULTS, ARCHIVE_MISSING, NEW_RESULT_DURING_UNDO -> HttpStatus.CONFLICT;
            case LOCKED, REFUSED_BY_FILE_SYSTEM -> HttpStatus.SERVICE_UNAVAILABLE;
        };
    }
}
