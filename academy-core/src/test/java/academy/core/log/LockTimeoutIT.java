package academy.core.log;

import academy.core.event.Event;
import academy.core.event.Events;
import academy.core.redact.Redactor;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** TEST-CONDITION-LOG-12: another process holds the lock longer than the budget. */
class LockTimeoutIT {

    @TempDir
    Path tmp;

    @Test
    @Timeout(value = 120, unit = TimeUnit.SECONDS)
    @TestCase("TEST-CONDITION-LOG-12")
    void appendGivesUpAfterTheBudgetWithOneWarningAndTheFileUnchanged() throws Exception {
        Path home = Files.createDirectories(tmp.resolve("home"));
        List<String> warnings = new ArrayList<>();
        Event before = Events.lessonViewed("rest-assured/01-first-request/theory-1");
        assertThat(new EventLog(home, Duration.ofSeconds(2), warnings::add, new Redactor(null)).append(before))
                .isEqualTo(AppendResult.WRITTEN);
        Path file = home.resolve("events.jsonl");
        byte[] snapshot = Files.readAllBytes(file);
        Path ready = tmp.resolve("holder.ready");

        Process holder = ChildJvm.start(LockHolder.class, tmp.resolve("holder.out"), file.toString(), ready.toString(), "3000");
        try {
            assertThat(ChildJvm.awaitFile(ready, holder, Duration.ofSeconds(60))).as("holder took the lock").isTrue();
            EventLog log = new EventLog(home, Duration.ofMillis(300), warnings::add, new Redactor(null));

            long start = System.nanoTime();
            AppendResult[] result = new AppendResult[1];
            assertThatCode(() -> result[0] = log.append(Events.testFinished())).doesNotThrowAnyException();
            long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

            assertThat(result[0]).isEqualTo(AppendResult.LOCK_TIMEOUT);
            assertThat(millis).as("gave up after the 300 ms budget, within budget plus 1 s").isBetween(250L, 1_300L);
            assertThat(warnings).singleElement().asString().contains("stayed locked for more than 300 ms")
                    .contains("not affected");
            assertThat(Files.readAllBytes(file)).as("file unchanged").isEqualTo(snapshot);

            // The lock covers only a sentinel byte past the data, so a reader is never blocked (Windows).
            List<String> readerWarnings = new ArrayList<>();
            assertThat(holder.isAlive()).as("the lock is still held while reading").isTrue();
            assertThat(new EventLogReader(home, readerWarnings::add).readAll()).containsExactly(before);
            assertThat(readerWarnings).isEmpty();

            assertThat(holder.waitFor(30, TimeUnit.SECONDS)).isTrue();
            assertThat(holder.exitValue()).isZero();
        } finally {
            ChildJvm.destroy(List.of(holder));
        }

        warnings.clear();
        assertThat(new EventLog(home, Duration.ofSeconds(2), warnings::add, new Redactor(null)).append(Events.planSet()))
                .as("appends work again once the lock is released").isEqualTo(AppendResult.WRITTEN);
        assertThat(warnings).isEmpty();
    }
}
