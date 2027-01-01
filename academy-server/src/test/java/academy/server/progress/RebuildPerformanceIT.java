package academy.server.progress;

import academy.server.Servers;
import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.catalog.LessonCatalog;
import academy.server.ingest.Ingestor;
import academy.testkit.EventBuilder;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The server rebuilds its read model from a synthetic log of 10,000 events in under 2 s (PERFORMANCE-03). The log is
 * built here from the course catalog, never committed (test-data.md, synthetic-10k.jsonl).
 */
@Tag("extended")
class RebuildPerformanceIT {

    private static final int EVENTS = 10_000;
    private static final Duration LIMIT = Duration.ofSeconds(2);

    @TestCase("PERFORMANCE-03")
    @Test
    void theServerRebuildsItsReadModelFromTenThousandEventsInUnderTwoSeconds(@TempDir Path home) throws IOException {
        Files.write(home.resolve("events.jsonl"), syntheticLog(), StandardCharsets.UTF_8);

        try (ConfigurableApplicationContext server = Servers.start(home)) {
            Ingestor ingestor = server.getBean(Ingestor.class);
            assertThat(ingestor.stats().applied()).as("events read at startup").isEqualTo(EVENTS);

            long started = System.nanoTime();
            ingestor.changeLog(() -> EVENTS, Duration.ofSeconds(30));
            Duration rebuild = Duration.ofNanos(System.nanoTime() - started);

            System.out.println("PERFORMANCE-03: rebuilt the read model from " + EVENTS + " events in "
                    + rebuild.toMillis() + " ms");
            assertThat(ingestor.stats().rebuilds()).as("full rebuilds").isEqualTo(1);
            assertThat(rebuild).as("time of the rebuild from " + EVENTS + " events").isLessThan(LIMIT);
        }
    }

    private static List<String> syntheticLog() {
        // Results for the course's graded items in turn, each with all its bugs and about half of them caught.
        List<CatalogItem> graded = LessonCatalog.read(Path.of("").toAbsolutePath(), warning -> { }).lessons().stream()
                .map(Lesson::items).flatMap(List::stream).filter(item -> item.total() > 0).toList();
        List<String> lines = new ArrayList<>();
        for (int event = 0; event < EVENTS; event++) {
            CatalogItem item = graded.get(event % graded.size());
            EventBuilder line = EventBuilder.testFinished(item.id()).with("status", "FAILED");
            for (int bug = 1; bug <= item.total(); bug++) {
                String verdict = (event + bug) % 2 == 0 ? "CAUGHT" : "ESCAPED";
                line.bug(item.id() + "-bug-" + bug, verdict, bug > item.visibleBugs(), null);
            }
            lines.add(line.json());
        }
        return lines;
    }
}
