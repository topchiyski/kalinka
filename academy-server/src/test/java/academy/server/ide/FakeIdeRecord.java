package academy.server.ide;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * What one fake IDE process received, read back from its record file.
 *
 * @param source where the arguments were read: "command line" (the system's own text, as a native Windows program
 *               reads it) or "java" (the arguments the JVM decoded)
 */
record FakeIdeRecord(String program, List<String> arguments, String source, Optional<String> electronRunAsNode,
                     Optional<String> nodeOptions, boolean inputEnded, Path folder) {
}
