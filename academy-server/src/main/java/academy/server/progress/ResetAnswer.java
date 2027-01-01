package academy.server.progress;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Objects;
import java.util.Optional;

/**
 * The answer to a reset.
 *
 * @param archive the archive file that holds the earlier results, by name only; left out when there was no log
 */
@JsonInclude(JsonInclude.Include.NON_ABSENT)
public record ResetAnswer(Optional<String> archive) {

    public ResetAnswer {
        Objects.requireNonNull(archive, "archive");
    }
}
