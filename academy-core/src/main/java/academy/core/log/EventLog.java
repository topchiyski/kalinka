package academy.core.log;

import academy.core.Warnings;
import academy.core.event.ErrorInfo;
import academy.core.event.Event;
import academy.core.event.EventJson;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.redact.Redactor;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

/**
 * The append-only event log {@code <home>/events.jsonl} (technical design 6.2 and section 7). It
 * never throws for a lock timeout or an I/O failure: it prints one warning and returns an
 * {@link AppendResult}, so a learner's test result never depends on the log.
 */
public final class EventLog {

    public static final String FILE_NAME = "events.jsonl";
    public static final Duration DEFAULT_LOCK_BUDGET = Duration.ofSeconds(2);

    /**
     * The one byte every writer locks, far past any data, so readers are never blocked: byte-range
     * locks are mandatory on Windows.
     */
    static final long SENTINEL_POSITION = Long.MAX_VALUE - 1;

    private static final ConcurrentMap<Path, ReentrantLock> JVM_LOCKS = new ConcurrentHashMap<>();
    private static final long RETRY_PAUSE_MILLIS = 5;

    /** One attempt at the cross-process lock: null while another process holds it. A seam for tests. */
    interface SentinelLock {
        /** The lock, or null while another process holds it, as {@link FileChannel#tryLock()} gives it. */
        FileLock tryLock(FileChannel channel) throws IOException;
    }

    /** The real attempt: an exclusive lock on the sentinel byte. */
    static final SentinelLock SENTINEL = channel -> channel.tryLock(SENTINEL_POSITION, 1, false);

    private final Path file;
    private final Duration lockBudget;
    private final Consumer<String> warnings;
    private final Redactor redactor;
    private final SentinelLock sentinelLock;

    /** A log in {@code home} with the default budget, system logger warnings and the current user's redactor. */
    public EventLog(Path home) {
        this(home, DEFAULT_LOCK_BUDGET, Warnings.systemLogger(), Redactor.forCurrentUser());
    }

    public EventLog(Path home, Duration lockBudget, Consumer<String> warnings, Redactor redactor) {
        this(home, lockBudget, warnings, redactor, SENTINEL);
    }

    EventLog(Path home, Duration lockBudget, Consumer<String> warnings, Redactor redactor, SentinelLock sentinelLock) {
        this.file = Objects.requireNonNull(home, "home").resolve(FILE_NAME).toAbsolutePath().normalize();
        this.lockBudget = Objects.requireNonNull(lockBudget, "lockBudget");
        this.warnings = Objects.requireNonNull(warnings, "warnings");
        this.redactor = Objects.requireNonNull(redactor, "redactor");
        this.sentinelLock = Objects.requireNonNull(sentinelLock, "sentinelLock");
    }

    /** The log file, as an absolute normalized path. */
    public Path file() {
        return file;
    }

    /**
     * Redacts the failure messages and appends the event as one line, under the in-JVM lock and
     * then the cross-process sentinel lock; both waits share one time budget. There is no fsync:
     * this protects against a process crash, not a power loss.
     *
     * @throws NullPointerException for a null event (a programming error)
     */
    public AppendResult append(Event event) {
        Objects.requireNonNull(event, "event");
        byte[] line = (EventJson.write(redacted(event)) + "\n").getBytes(StandardCharsets.UTF_8);
        long deadline = System.nanoTime() + lockBudget.toNanos();
        ReentrantLock jvmLock = jvmLock(file);
        if (!tryLockBefore(jvmLock, deadline)) {
            return timedOut();
        }
        try {
            return writeUnderSentinelLock(line, deadline);
        } finally {
            jvmLock.unlock();
        }
    }

    /** The in-JVM lock for one log file, shared by every EventLog instance on that file. */
    static ReentrantLock jvmLock(Path file) {
        return JVM_LOCKS.computeIfAbsent(file, _ -> new ReentrantLock());
    }

    /**
     * Runs {@code change} holding the in-JVM lock and the sentinel lock of the existing log, both had within one
     * time budget, as {@link #append} has them. Empty when a lock was not had in time. An append from this thread
     * inside {@code change} takes the in-JVM lock again, so it lands before any other writer in this JVM.
     *
     * @throws java.nio.file.NoSuchFileException when there is no log
     */
    <Result> Optional<Result> whileLocked(LockedChange<Result> change) throws IOException {
        long deadline = System.nanoTime() + lockBudget.toNanos();
        ReentrantLock jvmLock = jvmLock(file);
        if (!tryLockBefore(jvmLock, deadline)) {
            return Optional.empty();
        }
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            Optional<FileLock> lock = lockSentinel(channel, deadline);
            if (lock.isEmpty()) {
                return Optional.empty();
            }
            try (FileLock held = lock.get()) {
                return Optional.of(change.run());
            }
        } finally {
            jvmLock.unlock();
        }
    }

    private Event redacted(Event event) {
        if (!(event instanceof TestFinished finished)) {
            return event;
        }
        // FUNCTIONAL-REQUIREMENT-46: a caught bug's message is the learner's own text, redacted like error.message.
        List<BugResult> bugs = finished.bugs().stream()
                .map(bug -> bug.withFailure(redactor.redact(bug.failure())))
                .toList();
        TestFinished redacted = finished.withBugs(bugs);
        return finished.error() == null
                ? redacted : redacted.withError(new ErrorInfo(redactor.redact(finished.error().message())));
    }

    private static boolean tryLockBefore(ReentrantLock lock, long deadline) {
        try {
            return lock.tryLock(remaining(deadline), TimeUnit.NANOSECONDS);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private AppendResult timedOut() {
        warnings.accept("Kalinka: could not record this test result: " + file + " stayed locked for more than "
                + lockBudget.toMillis() + " ms. Your test result is not affected.");
        return AppendResult.LOCK_TIMEOUT;
    }

    private AppendResult writeUnderSentinelLock(byte[] line, long deadline) {
        try {
            Files.createDirectories(file.getParent());
            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE,
                    StandardOpenOption.CREATE)) {
                Optional<FileLock> lock = lockSentinel(channel, deadline);
                if (lock.isEmpty()) {
                    return timedOut();
                }
                try (FileLock held = lock.get()) {
                    writeLine(channel, line);
                }
            }
            return AppendResult.WRITTEN;
        } catch (IOException failure) {
            warnings.accept("Kalinka: could not record this test result in " + file + " (" + failure
                    + "). Your test result is not affected.");
            return AppendResult.IO_ERROR;
        }
    }

    private Optional<FileLock> lockSentinel(FileChannel channel, long deadline) throws IOException {
        while (true) {
            FileLock lock = sentinelLock.tryLock(channel);
            if (lock != null) {
                return Optional.of(lock);
            }
            long left = remaining(deadline);
            if (left <= 0) {
                return Optional.empty();
            }
            try {
                Thread.sleep(Math.min(RETRY_PAUSE_MILLIS, Math.max(1, TimeUnit.NANOSECONDS.toMillis(left))));
            } catch (InterruptedException _) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            }
        }
    }

    private static void writeLine(FileChannel channel, byte[] line) throws IOException {
        long size = channel.size();
        // A crash mid-write can leave the last line without its line end; close it before this one.
        boolean repair = size > 0 && lastByte(channel, size) != '\n';
        ByteBuffer buffer = ByteBuffer.allocate(line.length + (repair ? 1 : 0));
        if (repair) {
            buffer.put((byte) '\n');
        }
        buffer.put(line).flip();
        long position = size;
        while (buffer.hasRemaining()) {
            position += channel.write(buffer, position);
        }
    }

    private static int lastByte(FileChannel channel, long size) throws IOException {
        // Under the sentinel lock nobody can shorten the file between size() and this read.
        ByteBuffer one = ByteBuffer.allocate(1);
        channel.read(one, size - 1);
        return one.get(0);
    }

    private static long remaining(long deadline) {
        return deadline - System.nanoTime();
    }
}
