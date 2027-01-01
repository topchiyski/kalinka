package academy.server.ide;

import java.nio.file.Path;
import java.util.List;

/** One call the recording launcher received: the program, its arguments and the working folder. */
record LauncherCall(Path program, List<String> arguments, Path folder) {
}
