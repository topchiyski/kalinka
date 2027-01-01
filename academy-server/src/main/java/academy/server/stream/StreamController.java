package academy.server.stream;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** {@code GET /api/stream}: Server-Sent Events for the browser page (FUNCTIONAL-REQUIREMENT-7). */
@RestController
public class StreamController {

    private final EventStream stream;

    public StreamController(EventStream stream) {
        this.stream = stream;
    }

    /** A new stream; after a reconnect the browser's {@code Last-Event-ID} asks for what it missed. */
    @GetMapping(path = "/api/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        return stream.subscribe(lastEventId);
    }
}
