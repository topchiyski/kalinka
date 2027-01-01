package academy.server.stream;

import academy.server.AcademyServerProperties;
import academy.server.ingest.Delivery;
import academy.server.ingest.History;
import academy.server.ingest.IngestListener;
import academy.server.ingest.Ingestor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * The live stream behind {@code GET /api/stream} (TEST-CONDITION-SSE-01 to TEST-CONDITION-SSE-05).
 * Each ingested {@code test.finished} goes out as a {@code test.finished} event and a {@code progress} event, a
 * {@code Last-Event-ID} replays what came after it, and an unknown ID, a reset or a rebuild sends {@code resync};
 * every write to an emitter runs on the ingest thread, so replay and live delivery can neither skip nor repeat an
 * event.
 */
@Component
public class EventStream implements IngestListener, SmartLifecycle {

    private static final String TEST_FINISHED = "test.finished";
    private static final String PROGRESS = "progress";
    private static final String RESYNC = "resync";
    private static final String PING = " ping";
    private static final String CONNECTED = " connected";
    // No timeout: only the client, an error or shutdown ends a stream; spring.mvc.async.request-timeout=-1
    // keeps the container from ending an idle stream either.
    private static final long NO_TIMEOUT = 0L;
    private static final Duration WAIT = Duration.ofSeconds(5);
    private static final Logger LOG = LoggerFactory.getLogger(EventStream.class);

    private final Ingestor ingestor;
    private final Duration heartbeat;
    private final Set<SseEmitter> emitters = ConcurrentHashMap.newKeySet();
    private volatile boolean running;
    // True from construction until stop: the web server starts in an earlier phase than this lifecycle.
    private volatile boolean accepting = true;
    private volatile ScheduledFuture<?> heartbeatTask;

    public EventStream(Ingestor ingestor, AcademyServerProperties properties) {
        this.ingestor = ingestor;
        this.heartbeat = properties.sse().heartbeat();
        ingestor.addListener(this);
    }

    /** A new stream; replays after {@code lastEventId} when it is not null. */
    public SseEmitter subscribe(String lastEventId) {
        SseEmitter emitter = new SseEmitter(NO_TIMEOUT);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(_ -> emitters.remove(emitter));
        return ingestor.callOnIngestThread(history -> open(emitter, lastEventId, history), WAIT);
    }

    /** The number of open streams; only tests read it. */
    public int subscribers() {
        return emitters.size();
    }

    @Override
    public void delivered(Delivery delivery) {
        for (SseEmitter emitter : emitters) {
            sendDelivery(emitter, delivery);
        }
    }

    @Override
    public void resync() {
        for (SseEmitter emitter : emitters) {
            send(emitter, SseEmitter.event().name(RESYNC).data("{}"));
        }
    }

    private SseEmitter open(SseEmitter emitter, String lastEventId, History history) {
        // A first write, so the response headers go out now and the page shows "live" at once.
        send(emitter, SseEmitter.event().comment(CONNECTED));
        if (lastEventId != null && !lastEventId.isBlank()) {
            replay(emitter, history.after(lastEventId.strip()));
        }
        if (accepting) {
            emitters.add(emitter);
        } else {
            emitter.complete();
        }
        return emitter;
    }

    private void replay(SseEmitter emitter, Optional<List<Delivery>> missed) {
        if (missed.isEmpty()) {
            send(emitter, SseEmitter.event().name(RESYNC).data("{}"));
            return;
        }
        for (Delivery delivery : missed.get()) {
            sendDelivery(emitter, delivery);
        }
    }

    private void ping() {
        for (SseEmitter emitter : emitters) {
            send(emitter, SseEmitter.event().comment(PING));
        }
    }

    private void sendDelivery(SseEmitter emitter, Delivery delivery) {
        if (send(emitter, SseEmitter.event().name(TEST_FINISHED).id(delivery.eventId()).data(delivery.eventJson()))) {
            send(emitter, SseEmitter.event().name(PROGRESS).data(delivery.summaryJson()));
        }
    }

    private boolean send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
            return true;
        } catch (IOException | IllegalStateException gone) {
            // The client is gone: drop its stream.
            emitters.remove(emitter);
            LOG.debug("dropped a stream that could not be written: {}", gone.toString());
            return false;
        }
    }

    @Override
    public void start() {
        running = true;
        heartbeatTask = ingestor.scheduleOnIngestThread(this::ping, heartbeat);
    }

    /** Completes every open stream, so none holds the graceful shutdown (TEST-CONDITION-SSE-05). */
    @Override
    public void stop() {
        running = false;
        accepting = false;
        ScheduledFuture<?> task = heartbeatTask;
        if (task != null) {
            task.cancel(false);
        }
        try {
            ingestor.callOnIngestThread(history -> {
                completeAll();
                return null;
            }, WAIT);
        } catch (IllegalStateException _) {
            completeAll();
        }
        LOG.info("closed every live stream before shutdown");
    }

    private void completeAll() {
        for (SseEmitter emitter : emitters) {
            emitters.remove(emitter);
            emitter.complete();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** The highest phase stops first, before the web server's graceful shutdown. */
    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }
}
