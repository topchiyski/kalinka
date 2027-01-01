package academy.server.ide;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A launcher for the page tests that starts nothing: it records every launch, and answers that the file opened unless
 * a test asks for another answer.
 */
public final class SeenLaunches implements Launcher {

    private final List<SeenLaunch> launches = new CopyOnWriteArrayList<>();
    private volatile LaunchOutcome outcome = LaunchOutcome.OPENED;

    @Override
    public LaunchOutcome launch(Path program, List<String> arguments, Path folder) {
        launches.add(new SeenLaunch(program.getFileName().toString(), arguments));
        return outcome;
    }

    /** Every launch since the last reset, in order. */
    public List<SeenLaunch> launches() {
        return List.copyOf(launches);
    }

    /** From now on every launch answers that the IDE is still starting. */
    public void answerStarting() {
        outcome = LaunchOutcome.STARTING;
    }

    /** From now on every launch answers that the IDE ended with an exit code that is not 0. */
    public void answerExitCode() {
        outcome = LaunchOutcome.EXIT_CODE;
    }

    /** From now on every launch answers that the IDE did not start. */
    public void answerLaunchError() {
        outcome = LaunchOutcome.LAUNCH_ERROR;
    }

    /** Forgets every launch, and answers again that the file opened. */
    public void reset() {
        launches.clear();
        outcome = LaunchOutcome.OPENED;
    }
}
