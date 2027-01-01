package academy.server.page;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Where the learner writes an exercise's test, as the exercise locator read it from the course's files. It holds
 * strings and numbers only, and never an absolute path.
 *
 * @param item           the exercise's ID
 * @param path           the test file's path inside the course folder, its parts joined by "/"
 * @param fileName       the test file's name
 * @param line           the line to start writing at: the TODO line, or the @Lesson line when there is none
 * @param predictionLine the line of the prediction comment above it, or none
 */
record ExercisePlace(String item, String path, String fileName, int line, OptionalInt predictionLine) {

    ExercisePlace {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(predictionLine, "predictionLine");
    }

    /** The copy line, file name:line, for a learner to find the place by hand. */
    public String copyLine() {
        return fileName + ":" + line;
    }

    /** The prediction comment's place as file name:line, or none when the file holds no prediction comment. */
    public Optional<String> predictionPointer() {
        if (predictionLine.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(fileName + ":" + predictionLine.getAsInt());
    }
}
