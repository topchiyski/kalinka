package academy.server.page;

import academy.core.event.TestFinished;
import academy.server.Await;
import academy.server.Learner;
import academy.server.SseClient;
import academy.server.SseClient.SseEvent;
import academy.server.stream.EventStream;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The live update of Today, end to end on the server's side (screen contract spec TEST-CONDITION-CONTRACT-06): a run
 * lands in the event log, the stream tells the page that progress changed, and the next item the page then asks for
 * has moved on. The browser's half, htmx asking again on the event, is checked by hand.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LiveUpdateIT {

    private static final Duration WAIT = Duration.ofSeconds(5);
    private static final String FIRST = "rest-assured/01-first-request/exercise-1";
    private static final String NEXT = "rest-assured/02-response-bodies/exercise-1";

    @TempDir
    static Path home;

    /** The test's own academy home, never the learner's. */
    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    EventStream stream;

    /** A run that catches every visible bug of the next exercise moves Today's next item on to the one after it. */
    @TestCase("TEST-CONDITION-CONTRACT-06")
    @Test
    void aRunThatCompletesTheNextExerciseMovesTheNextItemOn() {
        assertThat(Learner.get(port, "/today/next-item")).as("control: before the run, lesson 01's exercise is next")
                .contains(FIRST);
        try (SseClient page = SseClient.connect(port, null)) {
            Await.until(WAIT, () -> stream.subscribers() >= 1, "the page's stream is open");
            TestFinished run = Learner.finished(FIRST, "PASSED", Learner.caught("bug-one"), Learner.caught("bug-two"),
                    Learner.caught("bug-three"));

            long start = System.nanoTime();
            new Learner(home).append(run);
            int notified = Learner.notify(port, run.id());
            SseEvent finished = page.next(WAIT);
            SseEvent progress = page.next(WAIT);
            String fragment = Learner.get(port, "/today/next-item");
            long millis = Duration.ofNanos(System.nanoTime() - start).toMillis();

            assertThat(notified).as("the notify is accepted").isEqualTo(204);
            assertThat(finished.name()).as("the stream's first event for the run").isEqualTo("test.finished");
            assertThat(progress.name()).as("the event on which the page asks for its live parts again")
                    .isEqualTo("progress");
            assertThat(fragment).as("the next item moved on to lesson 02's exercise").contains(NEXT)
                    .doesNotContain(FIRST);
            assertThat(fragment).as("lesson 02's title, as the learner sees it").contains(">Right shape, wrong data<");
            System.out.println("Live update: from the append to the new next item, " + millis + " ms");
        }
    }
}
