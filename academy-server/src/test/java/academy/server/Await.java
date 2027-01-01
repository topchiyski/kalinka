package academy.server;

import java.time.Duration;
import java.util.function.BooleanSupplier;

/** Polls a condition every 10 ms until it holds or the time is up. */
public final class Await {

    private Await() {
    }

    /** Returns the milliseconds it took; fails with {@code what} when {@code max} passes first. */
    public static long until(Duration max, BooleanSupplier condition, String what) {
        long start = System.nanoTime();
        long deadline = start + max.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("not within " + max.toMillis() + " ms: " + what);
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError("interrupted while waiting for: " + what, interrupted);
            }
        }
        return Duration.ofNanos(System.nanoTime() - start).toMillis();
    }
}
