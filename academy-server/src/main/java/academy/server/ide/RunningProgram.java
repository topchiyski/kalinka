package academy.server.ide;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;

/**
 * A process running on this computer: the program it runs and when it started.
 *
 * @param program the process's program file, as the operating system reports it
 */
record RunningProgram(Path program, Instant started) {

    RunningProgram {
        Objects.requireNonNull(program, "program");
        Objects.requireNonNull(started, "started");
    }
}
