package academy.restassured.content.fixtures;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A solution that passes on its first call in a JVM and fails on every later one. Its first graded run is
 * graded: the run on the bug-free Shelf passes, and each bug run fails by assertion. Every later run is not graded.
 */
class RedFromTheSecondRun {

    private static final AtomicInteger CALLS = new AtomicInteger();

    @Test
    @GradedAgainstBugs(of = "rest-assured/01-first-request/exercise-1")
    @Lesson("rest-assured/01-first-request/solution-1")
    void solution() {
        assertEquals(1, CALLS.incrementAndGet(), "a call after the first");
    }
}
