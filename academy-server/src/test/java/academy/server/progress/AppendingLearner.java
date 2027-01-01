package academy.server.progress;

import academy.core.event.Envelope;
import academy.core.event.LessonViewed;
import academy.core.log.AppendResult;
import academy.core.log.EventLog;
import academy.core.redact.Redactor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

/**
 * A learner's test JVM for TEST-CONDITION-API-13, run as its own process. Arguments: home, event count, ready file, go
 * file. It writes the ready file, waits for the go file, then appends {@code count} lesson.viewed events whose item is
 * {@code child-<sequence>}. Exit code 0 when every append returned WRITTEN.
 */
public final class AppendingLearner {

    private AppendingLearner() {
    }

    public static void main(String[] args) throws IOException {
        Path home = Path.of(args[0]);
        int count = Integer.parseInt(args[1]);
        Path ready = Path.of(args[2]);
        Path go = Path.of(args[3]);

        // A long budget: the test is about where each event lands during a reset, not about timeouts.
        EventLog log = new EventLog(home, Duration.ofSeconds(60), System.err::println, Redactor.forCurrentUser());
        Files.writeString(ready, "ready");
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (!Files.exists(go)) {
            if (System.nanoTime() > deadline) {
                System.err.println("no go file");
                System.exit(3);
            }
            Thread.onSpinWait();
        }
        Map<AppendResult, Integer> results = new EnumMap<>(AppendResult.class);
        for (int sequence = 0; sequence < count; sequence++) {
            LessonViewed event = new LessonViewed(Envelope.now("it", "child"), "child-%05d".formatted(sequence));
            results.merge(log.append(event), 1, Integer::sum);
        }
        System.out.println("child " + results);
        System.exit(results.getOrDefault(AppendResult.WRITTEN, 0) == count ? 0 : 2);
    }
}
