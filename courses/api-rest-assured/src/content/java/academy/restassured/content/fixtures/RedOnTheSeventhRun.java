package academy.restassured.content.fixtures;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** An example that passes six times in a JVM and fails on its seventh run. */
class RedOnTheSeventhRun {

    private static final AtomicInteger RUNS = new AtomicInteger();

    @Test
    void example() {
        assertNotEquals(7, RUNS.incrementAndGet(), "the seventh run of this example");
    }
}
