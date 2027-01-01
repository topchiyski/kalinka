package academy.server.stream;

import academy.core.event.TestFinished;
import academy.server.Learner;
import academy.server.SseClient;
import academy.server.SseClient.SseEvent;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A proxy for PERFORMANCE-01 (IDE run to browser update under 1 s). Measures from the moment a
 * test JVM would append its event (academy-core's EventLog) and notify the server exactly as
 * academy-junit does, until an SSE client receives the test.finished event. Rendering in the page
 * is excluded; the full PERFORMANCE-01 harness arrives later, so this test carries no test condition ID.
 */
@Tag("extended")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Performance01ProxyIT {

    private static final int RUNS = 100;
    private static final Duration WAIT = Duration.ofSeconds(5);

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    @Test
    void appendAndNotifyReachTheStreamWithinOneSecondAtP95() {
        Learner learner = new Learner(home);
        List<Long> micros = new ArrayList<>();
        try (SseClient client = SseClient.connect(port, null)) {
            for (int run = 0; run < RUNS; run++) {
                TestFinished event = Learner.finished("rest-assured/01-first-request/example-1", "PASSED");
                long start = System.nanoTime();
                learner.append(event);
                Learner.notify(port, event.id());
                SseEvent received = client.next(WAIT);
                while (!"test.finished".equals(received.name())) {
                    received = client.next(WAIT);
                }
                long elapsed = System.nanoTime() - start;
                assertThat(received.id()).as("run %d", run).isEqualTo(event.id());
                micros.add(elapsed / 1_000);
            }
        }
        List<Long> sorted = micros.stream().sorted().toList();
        long p50 = percentile(sorted, 50);
        long p95 = percentile(sorted, 95);
        long max = sorted.getLast();
        System.out.printf("PERFORMANCE-01 proxy | runs %d | p50 %.3f ms | p95 %.3f ms | max %.3f ms%n", RUNS,
                p50 / 1000.0, p95 / 1000.0, max / 1000.0);
        assertThat(p95).as("p95 in microseconds").isLessThan(1_000_000L);
    }

    /** Nearest-rank percentile of a sorted list. */
    static long percentile(List<Long> sorted, int percent) {
        int rank = (int) Math.ceil(percent / 100.0 * sorted.size());
        return sorted.get(Math.max(0, rank - 1));
    }
}
