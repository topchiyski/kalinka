package academy.server.ide;

import java.nio.file.Path;
import java.util.List;

/** Starts an IDE program; the seam where the tests put a launcher that only records its calls. */
interface Launcher {

    /** Starts {@code program} with {@code arguments} in {@code folder} and says how it went within the wait. */
    LaunchOutcome launch(Path program, List<String> arguments, Path folder);
}
