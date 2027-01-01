package academy.server.ide;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * A launcher that starts nothing: it records every call and answers that the file opened, or the outcome a test
 * sets. A test can hold each launch until it lets go, to send a second request while the first waits.
 */
final class RecordingLauncher implements Launcher {

    private static final long LONGEST_HOLD_SECONDS = 5;

    private final List<LauncherCall> calls = new CopyOnWriteArrayList<>();
    private volatile LaunchOutcome outcome = LaunchOutcome.OPENED;
    private volatile CountDownLatch hold = new CountDownLatch(0);

    @Override
    public LaunchOutcome launch(Path program, List<String> arguments, Path folder) {
        calls.add(new LauncherCall(program, List.copyOf(arguments), folder));
        try {
            hold.await(LONGEST_HOLD_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        return outcome;
    }

    List<LauncherCall> calls() {
        return List.copyOf(calls);
    }

    void answer(LaunchOutcome next) {
        outcome = next;
    }

    void holdLaunches() {
        hold = new CountDownLatch(1);
    }

    void letGo() {
        hold.countDown();
    }

    void reset() {
        calls.clear();
        outcome = LaunchOutcome.OPENED;
        hold.countDown();
        hold = new CountDownLatch(0);
    }
}
