package academy.server.page;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a lesson page adds after a press on Open in IDE (the lesson page's half of TEST-CONDITION-CONTRACT-12): nothing
 * when the file opened, one line that names the IDE while it is starting, otherwise why not and how to open the file by
 * hand. It holds no word of its own and never an absolute path.
 *
 * @param failure  why the file did not open, or none when it opened or the IDE is starting
 * @param starting the key of the starting line in messages.properties, or none when no IDE is starting
 */
record OpenOutcomeModel(Optional<Failure> failure, Optional<String> starting) {

    OpenOutcomeModel {
        Objects.requireNonNull(failure, "failure");
        Objects.requireNonNull(starting, "starting");
    }

    /** The failure as a list of one, or an empty list, so the page shows it by iterating. */
    public List<Failure> failureShown() {
        return failure.stream().toList();
    }

    /** The key of the starting line as a list of one, or an empty list, so the page shows it by iterating. */
    public List<String> startingShown() {
        return starting.stream().toList();
    }

    /**
     * Why the file did not open, and how to open it by hand.
     *
     * @param words    the key of the reason's sentence in messages.properties
     * @param copyLine the file name:line to paste in the IDE, or none when no single test file was found
     * @param keys     the key of the IDE's Go to File keys in messages.properties, or none when no IDE was chosen
     */
    record Failure(String words, Optional<String> copyLine, Optional<String> keys) {

        Failure {
            Objects.requireNonNull(words, "words");
            Objects.requireNonNull(copyLine, "copyLine");
            Objects.requireNonNull(keys, "keys");
        }

        /** The copy line as a list of one, or an empty list, so the page shows it by iterating. */
        public List<String> copyLineShown() {
            return copyLine.stream().toList();
        }

        /** The Go to File keys as a list of one, or an empty list, so the page shows them by iterating. */
        public List<String> keysShown() {
            return keys.stream().toList();
        }
    }
}
