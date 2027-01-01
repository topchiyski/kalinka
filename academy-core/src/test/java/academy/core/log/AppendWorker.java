package academy.core.log;

import academy.core.event.Envelope;
import academy.core.event.LessonViewed;
import academy.core.redact.Redactor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

/**
 * Child JVM for TEST-CONDITION-LOG-10. Arguments: home, worker name, event count, ready file, go file.
 * Writes the ready file, waits for the go file (so two workers start together), then appends
 * {@code count} lesson.viewed events whose item is {@code <name>-<sequence>}. Exit code 0 when
 * every append returned WRITTEN.
 */
public final class AppendWorker {

    private AppendWorker() {
    }

    public static void main(String[] args) throws Exception {
        Path home = Path.of(args[0]);
        String name = args[1];
        int count = Integer.parseInt(args[2]);
        Path ready = Path.of(args[3]);
        Path go = Path.of(args[4]);

        // A long budget: this test is about line integrity under contention, not about timeouts.
        EventLog log = new EventLog(home, Duration.ofSeconds(60), System.err::println, new Redactor(null));
        Files.writeString(ready, name);
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (!Files.exists(go)) {
            if (System.nanoTime() > deadline) {
                System.err.println(name + ": no go file");
                System.exit(3);
            }
            Thread.onSpinWait();
        }
        Map<AppendResult, Integer> results = new EnumMap<>(AppendResult.class);
        for (int number = 0; number < count; number++) {
            LessonViewed event = new LessonViewed(Envelope.now("it", name), "%s-%05d".formatted(name, number));
            results.merge(log.append(event), 1, Integer::sum);
        }
        System.out.println(name + " " + results);
        System.exit(results.getOrDefault(AppendResult.WRITTEN, 0) == count ? 0 : 2);
    }
}
