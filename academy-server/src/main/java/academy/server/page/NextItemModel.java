package academy.server.page;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Today's next item (TEST-CONDITION-CONTRACT-06): the first exercise, in lesson and item order, that no attempt has
 * completed, or none when every exercise is complete. It holds no word of its own.
 *
 * @param next the next exercise, or empty when there is none
 */
record NextItemModel(Optional<Exercise> next) {

    NextItemModel {
        Objects.requireNonNull(next, "next");
    }

    /** The next exercise as a list of one, or an empty list, so the page shows it by iterating. */
    public List<Exercise> shown() {
        return next.stream().toList();
    }

    /** Whether no exercise is left, so the page says every exercise is complete. */
    public boolean allComplete() {
        return next.isEmpty();
    }

    /**
     * One exercise as Today names it.
     *
     * @param lessonTitle   the title of its lesson, from the lesson's front-matter
     * @param lessonAddress the address of its lesson's page
     * @param item          the exercise's ID, which the page holds as data and never shows
     * @param number        its place among its lesson's exercises, from 1
     */
    record Exercise(String lessonTitle, String lessonAddress, String item, int number) {

        Exercise {
            Objects.requireNonNull(lessonTitle, "lessonTitle");
            Objects.requireNonNull(lessonAddress, "lessonAddress");
            Objects.requireNonNull(item, "item");
        }
    }
}
