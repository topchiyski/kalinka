package academy.server.page;

import academy.server.catalog.Lesson;
import academy.server.page.LessonPageModel.ExerciseOnPage;
import academy.server.progress.ItemSummary;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Works out a lesson page from the lesson, the learner's progress and the places the exercise locator found. */
final class LessonPageModelBuilder {

    private static final String PREDICTION = "prediction";

    private LessonPageModelBuilder() {
    }

    /** The lesson page of {@code lesson}: its words, its exercises with their places, and the prediction pointer. */
    static LessonPageModel build(Lesson lesson, List<ItemSummary> items, Map<String, ExercisePlace> places) {
        List<ExerciseOnPage> exercises = LessonsModelBuilder.exercises(lesson, LessonsModelBuilder.byItem(items))
                .stream()
                .map(exercise -> new ExerciseOnPage(exercise, Optional.ofNullable(places.get(exercise.item()))))
                .toList();
        return new LessonPageModel(lesson.title(), lesson.claim(), exercises, prediction(lesson, exercises));
    }

    private static Optional<String> prediction(Lesson lesson, List<ExerciseOnPage> exercises) {
        if (lesson.items().stream().noneMatch(item -> item.type().equals(PREDICTION))) {
            return Optional.empty();
        }
        return exercises.stream()
                .flatMap(exercise -> exercise.place().stream())
                .flatMap(place -> place.predictionPointer().stream())
                .findFirst();
    }
}
