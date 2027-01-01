package academy.server.ide;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Objects;
import java.util.Optional;

/**
 * The answer to {@code POST /api/ide/open}. It never holds an absolute path, the user's home or a program path: only
 * the file's name and line, so the page can build its copy line.
 *
 * @param result   opened, starting or failed; named for the JSON field the page reads, so the name is the contract
 * @param reason   why it failed; left out otherwise
 * @param ide      the short name of the IDE used, or none
 * @param fileName the opened file's name, once the file passed the checks
 * @param line     the line, once the file passed the checks
 */
@JsonInclude(JsonInclude.Include.NON_ABSENT)
public record OpenAnswer(String result, Optional<String> reason, String ide, Optional<String> fileName,
                  Optional<Integer> line) {

    private static final String FAILED = "failed";
    private static final String NO_IDE = "none";

    public OpenAnswer {
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(ide, "ide");
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(line, "line");
    }

    /** A request refused before any IDE was chosen. */
    static OpenAnswer refused(Reason reason) {
        return new OpenAnswer(FAILED, Optional.of(reason.word()), NO_IDE, Optional.empty(), Optional.empty());
    }

    /** A checked file for which this computer has no IDE. */
    static OpenAnswer noIde(OpenableFile file) {
        return new OpenAnswer(FAILED, Optional.of(Reason.NO_IDE_FOUND.word()), NO_IDE, Optional.of(file.fileName()),
                Optional.of(file.line()));
    }

    /** What the launch of {@code ide} on a checked file gave. */
    static OpenAnswer launched(LaunchOutcome outcome, Ide ide, OpenableFile file) {
        return switch (outcome) {
            case OPENED -> answered("opened", Optional.empty(), ide, file);
            case STARTING -> answered("starting", Optional.empty(), ide, file);
            case EXIT_CODE -> answered(FAILED, Optional.of(Reason.EXIT_CODE.word()), ide, file);
            case LAUNCH_ERROR -> answered(FAILED, Optional.of(Reason.LAUNCH_ERROR.word()), ide, file);
        };
    }

    private static OpenAnswer answered(
            String result, // named for the record component it fills: the JSON field the page reads
            Optional<String> reason, Ide ide, OpenableFile file) {
        return new OpenAnswer(result, reason, ide.id(), Optional.of(file.fileName()), Optional.of(file.line()));
    }
}
