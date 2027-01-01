package academy.server.progress;

import academy.core.log.AppendResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.Optional;

/**
 * {@code POST /api/plan}: stores the learner's weekly rhythm as a {@code plan.set} line. 204 when stored, 400 with a
 * plain message for bad input, 503 when the log could not be written; nothing is written then.
 */
@RestController
public class PlanController {

    private final ProgressLog progressLog;

    public PlanController(ProgressLog progressLog) {
        this.progressLog = progressLog;
    }

    /** 204 when stored, 400 with the first problem in the body, 503 when the log could not be written. */
    @PostMapping("/api/plan")
    public ResponseEntity<?> setPlan(@RequestBody JsonNode body) {
        Optional<String> problem = PlanRequest.problem(body);
        if (problem.isPresent()) {
            return ResponseEntity.badRequest().body(new Message(problem.get()));
        }
        if (progressLog.setPlan(PlanRequest.rhythm(body)) != AppendResult.WRITTEN) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new Message(ProgressMessages.PLAN_NOT_SAVED));
        }
        return ResponseEntity.noContent().build();
    }
}
