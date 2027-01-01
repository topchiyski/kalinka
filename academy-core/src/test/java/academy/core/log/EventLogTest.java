package academy.core.log;

import academy.core.event.Event;
import academy.core.event.Events;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.core.redact.Redactor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** EventLog behavior that the spec rows do not name: failures, redaction scope, the in-JVM lock. */
class EventLogTest {

    @TempDir
    Path tmp;

    final List<String> warnings = new ArrayList<>();

    EventLog log(Path home, Duration budget) {
        return new EventLog(home, budget, warnings::add, new Redactor("/home/anna smith"));
    }

    @Test
    void appendCreatesTheHomeFolderAndWritesOneLine() throws IOException {
        Path home = tmp.resolve("a").resolve("b");
        Event event = Events.planSet();

        assertThat(log(home, Duration.ofSeconds(2)).append(event)).isEqualTo(AppendResult.WRITTEN);

        assertThat(Files.readString(home.resolve("events.jsonl"))).isEqualTo(academy.core.event.EventJson.write(event) + "\n");
        assertThat(warnings).isEmpty();
    }

    @Test
    void anUnwritableHomeGivesIoErrorAndOneWarningWithoutThrowing() throws IOException {
        Path home = Files.writeString(tmp.resolve("home-is-a-file"), "x");

        assertThat(log(home, Duration.ofSeconds(2)).append(Events.planSet())).isEqualTo(AppendResult.IO_ERROR);

        assertThat(warnings).singleElement().asString().contains("could not record").contains("not affected");
        assertThat(Files.readString(home)).isEqualTo("x");
    }

    @Test
    void aNullEventIsAProgrammingErrorAndThrows() {
        assertThatThrownBy(() -> log(tmp, Duration.ofSeconds(1)).append(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void theInJvmLockIsSharedByInstancesAndItsWaitCountsAgainstTheBudget() throws Exception {
        EventLog log = log(tmp, Duration.ofMillis(200));
        ReentrantLock lock = EventLog.jvmLock(log.file());
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = Thread.ofPlatform().start(() -> {
            lock.lock();
            try {
                held.countDown();
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException _) {
                Thread.currentThread().interrupt();
            } finally {
                lock.unlock();
            }
        });
        try {
            assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
            long start = System.nanoTime();

            AppendResult result = log.append(Events.planSet());

            long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            assertThat(result).isEqualTo(AppendResult.LOCK_TIMEOUT);
            assertThat(millis).isBetween(150L, 1_200L);
            assertThat(warnings).singleElement().asString().contains("stayed locked for more than 200 ms");
            assertThat(Files.exists(log.file())).isFalse();
        } finally {
            release.countDown();
            holder.join();
        }
        warnings.clear();
        assertThat(log.append(Events.planSet())).isEqualTo(AppendResult.WRITTEN);
        assertThat(EventLog.jvmLock(log(tmp, Duration.ofSeconds(1)).file())).isSameAs(lock);
    }

    @Test
    void theInJvmLockIsReleasedAfterEachAppend() throws Exception {
        EventLog log = log(tmp, Duration.ofMillis(200));
        assertThat(log.append(Events.planSet())).isEqualTo(AppendResult.WRITTEN);

        AppendResult[] fromOtherThread = new AppendResult[1];
        Thread other = Thread.ofPlatform().start(() -> fromOtherThread[0] = log.append(Events.planSet()));
        other.join();

        assertThat(fromOtherThread[0]).isEqualTo(AppendResult.WRITTEN);
        assertThat(EventLog.jvmLock(log.file()).isLocked()).isFalse();
    }

    @Test
    void aBusySentinelLockIsRetriedUntilTheBudgetRunsOut() throws IOException {
        int[] attempts = {0};
        EventLog log = new EventLog(tmp, Duration.ofMillis(200), warnings::add, new Redactor(null), channel -> {
            attempts[0]++;
            return null;
        });
        long start = System.nanoTime();

        AppendResult result = log.append(Events.planSet());

        long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        assertThat(result).isEqualTo(AppendResult.LOCK_TIMEOUT);
        assertThat(millis).isBetween(190L, 1_200L);
        assertThat(attempts[0]).as("retries pause between attempts").isBetween(2, 100);
        assertThat(warnings).singleElement().asString().contains("stayed locked for more than 200 ms");
        assertThat(Files.size(log.file())).as("nothing written").isZero();
    }

    @Test
    void aSentinelLockFreedDuringTheBudgetIsTaken() throws IOException {
        int[] attempts = {0};
        EventLog log = new EventLog(tmp, Duration.ofSeconds(5), warnings::add, new Redactor(null), channel -> {
            attempts[0]++;
            return attempts[0] < 3 ? null : EventLog.SENTINEL.tryLock(channel);
        });

        assertThat(log.append(Events.planSet())).isEqualTo(AppendResult.WRITTEN);

        assertThat(attempts[0]).isEqualTo(3);
        assertThat(warnings).isEmpty();
        assertThat(Files.readAllLines(log.file())).hasSize(1);
    }

    @Test
    void anInterruptWhileWaitingForTheSentinelLockGivesUpAndKeepsTheFlag() {
        EventLog log = new EventLog(tmp, Duration.ofSeconds(5), warnings::add, new Redactor(null), channel -> {
            Thread.currentThread().interrupt();
            return null;
        });
        try {
            assertThat(log.append(Events.planSet())).isEqualTo(AppendResult.LOCK_TIMEOUT);
            assertThat(Thread.interrupted()).as("interrupt flag kept").isTrue();
            assertThat(warnings).hasSize(1);
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void anInterruptedWriterGivesUpWithOneWarning() {
        EventLog log = log(tmp, Duration.ofSeconds(5));
        ReentrantLock lock = EventLog.jvmLock(log.file());
        Thread holder = Thread.ofPlatform().start(lock::lock);
        try {
            holder.join();
            Thread.currentThread().interrupt();

            assertThat(log.append(Events.planSet())).isEqualTo(AppendResult.LOCK_TIMEOUT);
            assertThat(Thread.interrupted()).as("interrupt flag kept").isTrue();
            assertThat(warnings).hasSize(1);
        } catch (InterruptedException interrupted) {
            throw new AssertionError(interrupted);
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void onlyErrorMessageIsRedactedAndTruncated() throws IOException {
        String longTail = "x".repeat(600);
        TestFinished event = new TestFinished(Events.envelope("ide"), "item-/home/anna smith", "PASSED", 3, List.of(),
                new academy.core.event.ErrorInfo("at /home/anna smith/Test.java " + longTail));

        assertThat(log(tmp, Duration.ofSeconds(2)).append(event)).isEqualTo(AppendResult.WRITTEN);

        TestFinished read = (TestFinished) new EventLogReader(tmp, warnings::add).readAll().getFirst();
        assertThat(read.item()).isEqualTo("item-/home/anna smith");
        assertThat(read.error().message()).startsWith("at ~/Test.java xxx").endsWith(Redactor.TRUNCATION_MARKER)
                .hasSize(Redactor.MAX_LENGTH + Redactor.TRUNCATION_MARKER.length());
        assertThat(read).isEqualTo(event.withError(new academy.core.event.ErrorInfo(read.error().message())));
    }

    TestFinished writtenAndReadBack(BugResult bug) {
        TestFinished event = new TestFinished(Events.envelope("ide"),
                "rest-assured/03-collections-and-pagination/exercise-2", "PASSED", 3, List.of(bug), null);
        assertThat(log(tmp, Duration.ofSeconds(2)).append(event)).isEqualTo(AppendResult.WRITTEN);
        return (TestFinished) new EventLogReader(tmp, warnings::add).readAll().getFirst();
    }

    @Test
    void aBugsFailureMessageIsRedactedAndTruncatedLikeTheErrorMessage() {
        BugResult caught = new BugResult("bug-a", Verdict.CAUGHT, false, null,
                "at /home/anna smith/Test.java " + "x".repeat(600));

        TestFinished read = writtenAndReadBack(caught);

        assertThat(read.bugs().getFirst().failure()).startsWith("at ~/Test.java xxx")
                .endsWith(Redactor.TRUNCATION_MARKER)
                .hasSize(Redactor.MAX_LENGTH + Redactor.TRUNCATION_MARKER.length());
    }

    @Test
    void aBugsHintIsTheCatalogsOwnTextAndIsWrittenAsItIs() {
        BugResult escaped = new BugResult("bug-b", Verdict.ESCAPED, false, "Look in /home/anna smith", null);

        TestFinished read = writtenAndReadBack(escaped);

        assertThat(read.bugs()).containsExactly(escaped);
    }

    @Test
    void anEventWithoutErrorIsWrittenUnchanged() {
        TestFinished event = Events.testFinished();

        log(tmp, Duration.ofSeconds(2)).append(event);

        assertThat(new EventLogReader(tmp, warnings::add).readAll()).containsExactly(event);
    }

    @Test
    void aFileEndingWithANewlineGetsNoExtraBlankLine() throws IOException {
        Files.writeString(tmp.resolve("events.jsonl"), "{}\n", StandardCharsets.UTF_8);

        log(tmp, Duration.ofSeconds(2)).append(Events.planSet());

        assertThat(Files.readString(tmp.resolve("events.jsonl"))).startsWith("{}\n{\"v\":1").doesNotContain("\n\n");
    }

    @Test
    void theDefaultConstructorUsesTheEventsFileInTheHome() {
        assertThat(new EventLog(tmp).file()).isEqualTo(tmp.resolve("events.jsonl").toAbsolutePath().normalize());
        assertThat(EventLog.DEFAULT_LOCK_BUDGET).isEqualTo(Duration.ofSeconds(2));
        assertThat(EventLog.SENTINEL_POSITION).isEqualTo(Long.MAX_VALUE - 1);
    }
}
