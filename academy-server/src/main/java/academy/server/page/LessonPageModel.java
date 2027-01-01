package academy.server.page;

import academy.server.page.LessonsModel.ExerciseEntry;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A lesson page (TEST-CONDITION-CONTRACT-10): the title and the claim word for word from the front-matter, each
 * exercise with its state and its place, and the pointer to the prediction in the learner's test file. Nothing here is
 * stored or scored, and it holds no word of its own.
 *
 * @param title      the lesson's title, from its front-matter
 * @param claim      the lesson's claim, from its front-matter
 * @param exercises  the lesson's exercises, in front-matter order
 * @param prediction the prediction comment's place as file name:line, or none
 */
record LessonPageModel(String title, String claim, List<ExerciseOnPage> exercises, Optional<String> prediction) {

    LessonPageModel {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(claim, "claim");
        exercises = List.copyOf(exercises);
        Objects.requireNonNull(prediction, "prediction");
    }

    /** The prediction pointer as a list of one, or an empty list, so the page shows it by iterating. */
    public List<String> predictionShown() {
        return prediction.stream().toList();
    }

    /**
     * One exercise on the lesson page.
     *
     * @param exercise the exercise, its number and its state, as the Lessons page names it
     * @param place    where the learner writes its test, or none when the locator found no single place
     */
    record ExerciseOnPage(ExerciseEntry exercise, Optional<ExercisePlace> place) {

        ExerciseOnPage {
            Objects.requireNonNull(exercise, "exercise");
            Objects.requireNonNull(place, "place");
        }

        /** The place as a list of one, or an empty list, so the page shows the copy line by iterating. */
        public List<ExercisePlace> placeShown() {
            return place.stream().toList();
        }

        /** The address that opens this exercise's file, under its lesson's page at {@code lessonAddress}. */
        public String openAddress(String lessonAddress) {
            return lessonAddress + "/exercises/" + exercise.number() + "/open";
        }
    }
}
