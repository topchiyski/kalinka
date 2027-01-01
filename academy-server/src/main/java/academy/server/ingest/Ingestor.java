package academy.server.ingest;

import academy.core.event.Event;
import academy.core.event.EventJson;
import academy.core.event.LessonViewed;
import academy.core.event.PlanSet;
import academy.core.event.ProgressReset;
import academy.core.event.TestFinished;
import academy.core.home.AcademyHome;
import academy.core.log.EventLogReader;
import academy.core.log.ReadResult;
import academy.core.redact.Redactor;
import academy.server.AcademyServerProperties;
import academy.server.catalog.LessonCatalog;
import academy.server.progress.ItemEvidence;
import academy.server.progress.ItemSummary;
import academy.server.progress.ProgressView;
import academy.server.progress.ReadModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The single-threaded event ingestor (TEST-CONDITION-API-01 to TEST-CONDITION-API-05).
 * One thread owns the offset, the seen IDs, the read model and the delivery history, and runs every ingest and
 * every task other components submit, so runs never overlap and the stream sees events in log order; each run
 * applies the new lines in file order, skips IDs it has seen and reads a log shorter than the offset again from 0.
 * An event that arrives while the server runs has its own log line; a read of the whole log, at the start or again
 * later, has one line with its counts.
 */
@Component
public class Ingestor implements InitializingBean, DisposableBean {

    private static final String THREAD_NAME = "academy-ingest";
    private static final Logger LOG = LoggerFactory.getLogger(Ingestor.class);
    private static final Redactor REDACTOR = Redactor.forCurrentUser();
    private static final Duration STARTUP_LIMIT = Duration.ofMinutes(2);

    private final AcademyHome home;
    private final Duration pollInterval;
    private final JsonMapper json;
    private final EventLogReader reader;
    private final ScheduledExecutorService executor;
    private final List<IngestListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean runPending = new AtomicBoolean();
    private final Optional<String> devProfile;
    private final Clock clock;

    // Owned by the ingest thread.
    private long offset;
    private final Set<String> seen = new HashSet<>();
    private final ReadModel model;
    private final List<Delivery> history = new ArrayList<>();
    private final Map<String, Integer> historyIndex = new HashMap<>();
    private long runs;
    private long linesRead;
    private long applied;
    private long duplicates;
    private long rebuilds;

    // Published by the ingest thread.
    private volatile Snapshot published;
    private volatile IngestStats stats = IngestStats.ZERO;

    // The progress answer and the skill card's evidence, published together so the two always agree.
    private record Snapshot(ProgressView progress, Map<String, ItemEvidence> evidence) {
    }

    // What the listeners hear about one applied event.
    private sealed interface Notice {

        /** A {@code test.finished} was applied to the read model. */
        record Delivered(Delivery delivery) implements Notice {
        }

        /** A reset or a plan changed the read model in a way no delivery carries; listeners fetch it again. */
        record Resync() implements Notice {
        }
    }

    public Ingestor(AcademyHome home, AcademyServerProperties properties, JsonMapper json, LessonCatalog catalog,
                    Clock clock) {
        this.home = home;
        this.pollInterval = properties.ingest().pollInterval();
        this.json = json;
        this.reader = new EventLogReader(home.path(), Ingestor::warnSkipped);
        this.devProfile = home.isDefault() ? Optional.empty() : Optional.of(home.path().toString());
        this.clock = clock;
        this.model = new ReadModel(catalog, LOG::warn);
        publishSnapshot();
        ScheduledThreadPoolExecutor pool = new ScheduledThreadPoolExecutor(1, task -> {
            Thread thread = new Thread(task, THREAD_NAME);
            thread.setDaemon(true);
            return thread;
        });
        pool.setRemoveOnCancelPolicy(true);
        this.executor = pool;
    }

    /**
     * Reads the whole log before the web server accepts requests (TEST-CONDITION-API-04, TEST-CONDITION-API-05), then
     * starts the poll.
     */
    @Override
    public void afterPropertiesSet() throws Exception {
        LOG.info("reading event log {}", logPath());
        CompletableFuture.runAsync(() -> runSafely(this::readWholeLog), executor)
                .get(STARTUP_LIMIT.toMillis(), TimeUnit.MILLISECONDS);
        long millis = pollInterval.toMillis();
        executor.scheduleWithFixedDelay(this::runOnce, millis, millis, TimeUnit.MILLISECONDS);
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
    }

    /** A notify arrived: run once more as soon as possible; pending requests are merged. */
    public void requestRun() {
        if (runPending.compareAndSet(false, true)) {
            try {
                executor.execute(() -> {
                    runPending.set(false);
                    runOnce();
                });
            } catch (RejectedExecutionException _) { // the executor is shut down: the server is stopping
                runPending.set(false);
            }
        }
    }

    /** The progress answer as of the last ingest run. */
    public ProgressView progress() {
        return published.progress();
    }

    /** Each attempted item's evidence for the skill card, from the same snapshot as {@link #progress()}. */
    public Map<String, ItemEvidence> evidence() {
        return published.evidence();
    }

    /** The counts of the ingest runs so far: lines read, events applied and skipped, rebuilds. */
    public IngestStats stats() {
        return stats;
    }

    /** The event log this server reads. */
    public Path logFile() {
        return reader.file();
    }

    /** The academy home the server was started with. */
    public AcademyHome home() {
        return home;
    }

    /** Listeners are called on the ingest thread for every later event. */
    public void addListener(IngestListener listener) {
        listeners.add(listener);
    }

    /** Runs {@code task} on the ingest thread, ordered with every ingest run, and waits for it. */
    public <Result> Result callOnIngestThread(Function<History, Result> task, Duration max) {
        try {
            return CompletableFuture.supplyAsync(() -> task.apply(this::after), executor)
                    .get(max.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while waiting for the ingest thread", interrupted);
        } catch (ExecutionException failed) {
            throw new IllegalStateException("task on the ingest thread failed", failed.getCause());
        } catch (TimeoutException late) {
            throw new IllegalStateException("ingest thread did not answer within " + max, late);
        }
    }

    /**
     * Runs a change of the event log, such as a reset or its undo, on the ingest thread, then reads the whole log again
     * and tells every stream to fetch again. The log may now be longer than the stored offset, so the size test of a
     * normal run would miss the change.
     */
    public <Result> Result changeLog(Supplier<Result> change, Duration max) {
        return callOnIngestThread(_ -> {
            Result outcome = change.get();
            LOG.info("event log {} changed by the server; reading it again from the start", logPath());
            rebuild();
            return outcome;
        }, max);
    }

    /**
     * Runs {@code task} on the ingest thread every {@code period}; a failing run is logged and the schedule goes on.
     */
    public ScheduledFuture<?> scheduleOnIngestThread(Runnable task, Duration period) {
        long millis = period.toMillis();
        return executor.scheduleAtFixedRate(() -> {
            try {
                task.run();
            } catch (RuntimeException failure) { // a periodic task that throws is never run again, so log it and go on
                LOG.warn("scheduled task on the ingest thread failed", failure);
            }
        }, millis, millis, TimeUnit.MILLISECONDS);
    }

    private void runOnce() {
        runSafely(this::readNewLines);
    }

    private void runSafely(Runnable ingestRun) {
        try {
            ingestRun.run();
        } catch (RuntimeException failure) { // the ingest loop boundary: the next run tries again
            LOG.error("ingest run failed; the next run tries again", failure);
        }
    }

    private void readNewLines() {
        if (logSize() < offset) {
            // Another process rotated the log, so it is shorter than the offset.
            LOG.warn("event log {} is shorter than the stored offset {}; reading it again from the start",
                    logPath(), offset);
            rebuild();
            return;
        }
        ReadResult read = reader.readFrom(offset);
        read.events().forEach(this::ingestLive);
        finishRun(read);
    }

    private void ingestLive(Event event) {
        if (!remember(event)) {
            LOG.info("event.skipped reason=duplicate type={} id={}", event.type(), event.id());
            return;
        }
        Optional<Notice> notice = apply(event);
        logIngested(event);
        notice.ifPresent(this::publish);
    }

    // One line for the whole read; a line for every old event made a long log slow to read.
    private void readWholeLog() {
        long appliedBefore = applied;
        long duplicatesBefore = duplicates;
        ReadResult read = reader.readFrom(offset);
        for (Event event : read.events()) {
            if (remember(event)) {
                apply(event);
            }
        }
        finishRun(read);
        LOG.info("event log {} read from the start: applied={} duplicates={} unknownTypes={}", logPath(),
                applied - appliedBefore, duplicates - duplicatesBefore, read.unknownTypeLines());
    }

    private void rebuild() {
        offset = 0;
        seen.clear();
        model.reset();
        history.clear();
        historyIndex.clear();
        rebuilds++;
        readWholeLog();
        listeners.forEach(IngestListener::resync);
    }

    private void finishRun(ReadResult read) {
        long lines = read.events().size() + read.unknownTypeLines();
        if (lines > 0) {
            LOG.debug("ingest batch: {} lines read from offset {} to {}", lines, offset, read.nextOffset());
        }
        offset = read.nextOffset();
        runs++;
        linesRead += lines;
        // Every run, events or not, so the current week of the weekly rhythm follows the clock.
        publishSnapshot();
        stats = new IngestStats(runs, linesRead, lines, applied, duplicates, offset, rebuilds);
    }

    // False for an event whose ID was seen before; it is counted and changes nothing.
    private boolean remember(Event event) {
        boolean firstSeen = seen.add(event.id());
        if (!firstSeen) {
            duplicates++;
        }
        return firstSeen;
    }

    private Optional<Notice> apply(Event event) {
        applied++;
        return switch (event) {
            case TestFinished finished -> Optional.of(applyTestFinished(finished));
            case ProgressReset reset -> Optional.of(applyReset(reset));
            case LessonViewed viewed -> {
                model.apply(viewed);
                yield Optional.empty();
            }
            case PlanSet planSet -> Optional.of(applyPlanSet(planSet));
        };
    }

    private Notice applyPlanSet(PlanSet planSet) {
        model.apply(planSet);
        // The plan is in the progress answer only, not in a test.finished delivery: open pages fetch it again.
        return new Notice.Resync();
    }

    private Notice applyTestFinished(TestFinished finished) {
        ItemSummary summary = model.apply(finished);
        Delivery delivery = new Delivery(finished.id(), EventJson.write(finished), json.writeValueAsString(summary));
        historyIndex.put(finished.id(), history.size());
        history.add(delivery);
        return new Notice.Delivered(delivery);
    }

    private Notice applyReset(ProgressReset reset) {
        model.reset();
        // A Last-Event-ID from before the reset must get "resync", never a replay of old events.
        history.clear();
        historyIndex.clear();
        return new Notice.Resync();
    }

    private static void logIngested(Event event) {
        switch (event) {
            case TestFinished finished -> LOG.info("event.ingested type={} id={} item={} status={} bugs={}",
                    finished.type(), finished.id(), finished.item(), finished.status(), finished.bugs().size());
            case LessonViewed viewed ->
                    LOG.info("event.ingested type={} id={} item={}", viewed.type(), viewed.id(), viewed.item());
            case PlanSet planSet -> LOG.info("event.ingested type={} id={}", planSet.type(), planSet.id());
            case ProgressReset reset -> LOG.info("event.ingested type={} id={}", reset.type(), reset.id());
        }
    }

    private void publish(Notice notice) {
        publishSnapshot();
        switch (notice) {
            case Notice.Delivered delivered -> listeners.forEach(listener -> listener.delivered(delivered.delivery()));
            case Notice.Resync() -> listeners.forEach(IngestListener::resync);
        }
    }

    private void publishSnapshot() {
        published = new Snapshot(model.view(clock.instant(), devProfile), model.evidence());
    }

    private Optional<List<Delivery>> after(String eventId) {
        Integer index = historyIndex.get(eventId);
        if (index == null) {
            return Optional.empty();
        }
        return Optional.of(List.copyOf(history.subList(index + 1, history.size())));
    }

    // The reader names the line number, the file and the reason; the file's home part becomes "~".
    private static void warnSkipped(String warning) {
        LOG.warn("{}", REDACTOR.redact(warning));
    }

    private String logPath() {
        return REDACTOR.redact(reader.file().toString());
    }

    private long logSize() {
        try {
            return Files.size(reader.file());
        } catch (NoSuchFileException _) {
            return 0;
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read the size of " + reader.file(), failure);
        }
    }
}
