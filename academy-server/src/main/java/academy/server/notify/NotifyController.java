package academy.server.notify;

import academy.server.ingest.Ingestor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code POST /api/events/notify}: the listener's hint that new lines are in the log.
 * The body is {@code {"id":"<event id>"}}, and the ID is only logged, never trusted: the log is the source of truth,
 * so any body gets 204 and one ingest run.
 */
@RestController
public class NotifyController {

    private static final int MAX_LOGGED_ID = 64;
    private static final Logger LOG = LoggerFactory.getLogger(NotifyController.class);

    private final Ingestor ingestor;
    private final JsonMapper json;

    public NotifyController(Ingestor ingestor, JsonMapper json) {
        this.ingestor = ingestor;
        this.json = json;
    }

    /** Always 204: the body is only logged, and the next ingest run reads the log itself. */
    @PostMapping("/api/events/notify")
    public ResponseEntity<Void> notifyNewEvents(@RequestBody(required = false) String body) {
        LOG.debug("notify id={}", loggableId(body));
        ingestor.requestRun();
        return ResponseEntity.noContent().build();
    }

    private String loggableId(String body) {
        // The ID from the body, cut to 64 printable characters so it cannot forge log lines.
        if (body == null || body.isBlank()) {
            return "-";
        }
        try {
            JsonNode id = json.readTree(body).get("id");
            if (id == null || !id.isString()) {
                return "-";
            }
            String text = id.stringValue().replaceAll("[^\\x21-\\x7E]", "?");
            return text.length() > MAX_LOGGED_ID ? text.substring(0, MAX_LOGGED_ID) : text;
        } catch (JacksonException _) {
            return "-";
        }
    }
}
