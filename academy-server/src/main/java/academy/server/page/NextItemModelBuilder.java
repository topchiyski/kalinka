package academy.server.page;

import academy.server.catalog.Lesson;
import academy.server.page.LessonsModel.ExerciseEntry;
import academy.server.page.LessonsModel.State;
import academy.server.page.NextItemModel.Exercise;
import academy.server.progress.ItemSummary;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Works out Today's next item from the lessons of the clone and the learner's progress. */
final class NextItemModelBuilder {

    private NextItemModelBuilder() {
    }

    /** The first exercise, in lesson and item order, that no attempt has completed. */
    static NextItemModel build(List<Lesson> lessons, List<ItemSummary> items) {
        Map<String, ItemSummary> summaries = LessonsModelBuilder.byItem(items);
        for (Lesson lesson : lessons) {
            Optional<ExerciseEntry> open = LessonsModelBuilder.exercises(lesson, summaries).stream()
                    .filter(exercise -> exercise.state() != State.COMPLETE).findFirst();
            if (open.isPresent()) {
                return new NextItemModel(Optional.of(new Exercise(lesson.title(), LessonsModelBuilder.address(lesson),
                        open.get().item(), open.get().number())));
            }
        }
        return new NextItemModel(Optional.empty());
    }
}
