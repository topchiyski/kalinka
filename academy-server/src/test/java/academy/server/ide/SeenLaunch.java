package academy.server.ide;

import java.util.List;
import java.util.Objects;

/**
 * What one launch of an IDE received, as text, so a page test reads it without a path of its own.
 *
 * @param program   the file name of the program that would have started
 * @param arguments the arguments it would have received, in order
 */
public record SeenLaunch(String program, List<String> arguments) {

    public SeenLaunch {
        Objects.requireNonNull(program, "program");
        arguments = List.copyOf(arguments);
    }
}
