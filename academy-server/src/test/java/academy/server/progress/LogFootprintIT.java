package academy.server.progress;

import academy.core.event.Envelope;
import academy.core.event.ErrorInfo;
import academy.core.event.Event;
import academy.core.event.LessonViewed;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.core.redact.Redactor;
import academy.server.Learner;
import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.catalog.LessonCatalog;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A whole run of course 1 leaves under 10 MB of progress data (PERFORMANCE-04, NON-FUNCTIONAL-REQUIREMENT-6). The run
 * is synthetic and an upper bound: every item with planted bugs gets 5 attempts and a lesson view before each, every bug
 * is in every attempt, and every message is at its 500-character limit.
 */
@Tag("extended")
class LogFootprintIT {

    private static final long LIMIT_BYTES = 10L * 1024 * 1024;
    private static final int ATTEMPTS = 5;
    private static final String LONGEST_MESSAGE = "m".repeat(Redactor.MAX_LENGTH);

    private final String session = "jvm-run-" + UUID.randomUUID();
    private Instant clock = Instant.parse("2026-12-01T08:00:00Z");

    @TestCase("PERFORMANCE-04")
    @Test
    void aWholeCourseRunWithFiveAttemptsPerGradedItemStaysUnderTenMegabytes(@TempDir Path home) throws IOException {
        List<CatalogItem> graded = LessonCatalog.read(Path.of("").toAbsolutePath(), warning -> { }).lessons().stream()
                .map(Lesson::items).flatMap(List::stream).filter(item -> item.total() > 0).toList();
        Learner learner = new Learner(home);
        for (CatalogItem item : graded) {
            for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
                learner.append(new LessonViewed(nextEnvelope(), item.id()), finished(item));
            }
        }

        long bytes = Files.size(home.resolve("events.jsonl"));

        System.out.println("PERFORMANCE-04: " + graded.size() + " graded items, " + ATTEMPTS + " attempts each: "
                + bytes + " bytes of progress data");
        assertThat(graded).as("graded items in the course catalog").isNotEmpty();
        assertThat(bytes).as("bytes in events.jsonl after the whole course").isLessThan(LIMIT_BYTES);
    }

    private TestFinished finished(CatalogItem item) {
        List<BugResult> bugs = new ArrayList<>();
        for (int bug = 1; bug <= item.visibleBugs(); bug++) {
            bugs.add(new BugResult(item.id() + "-bug-" + bug, Verdict.CAUGHT, false, null, LONGEST_MESSAGE));
        }
        for (int bug = 1; bug <= item.hiddenBugs(); bug++) {
            // A hidden bug never carries a message or a hint (GRADER-RULE-5).
            bugs.add(new BugResult(item.id() + "-hidden-" + bug, Verdict.ESCAPED, true, null, null));
        }
        return new TestFinished(nextEnvelope(), item.id(), "FAILED", 412, bugs, new ErrorInfo(LONGEST_MESSAGE));
    }

    private Envelope nextEnvelope() {
        clock = clock.plusSeconds(30);
        return new Envelope(Event.VERSION, Event.newId(), clock, "ide", session);
    }
}
