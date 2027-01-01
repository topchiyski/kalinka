package academy.server.page;

import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.page.LessonsModel.CourseEntry;
import academy.server.page.LessonsModel.ExerciseEntry;
import academy.server.page.LessonsModel.LessonEntry;
import academy.server.page.LessonsModel.State;
import academy.server.progress.CourseProgress;
import academy.server.progress.ItemSummary;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Works out the Lessons page from the lessons of the clone and the learner's progress. */
final class LessonsModelBuilder {

    // Only an exercise is ever completed by a test run; the read model counts the course's items the same way.
    private static final String EXERCISE = "exercise";
    private static final String ADDRESS = "/lessons/";

    private LessonsModelBuilder() {
    }

    /** Every course with its counts, its lessons in order, and the state of each exercise. */
    static LessonsModel build(List<Lesson> lessons, List<ItemSummary> items, List<CourseProgress> courses) {
        Map<String, ItemSummary> summaries = byItem(items);
        return new LessonsModel(courses.stream().map(course -> course(course, lessons, summaries)).toList());
    }

    /** The exercises of {@code lesson}, numbered from 1 in front-matter order, each with its state. */
    static List<ExerciseEntry> exercises(Lesson lesson, Map<String, ItemSummary> summaries) {
        List<CatalogItem> exercises = lesson.items().stream().filter(item -> item.type().equals(EXERCISE)).toList();
        return IntStream.range(0, exercises.size())
                .mapToObj(index -> exercise(exercises.get(index), index + 1, summaries)).toList();
    }

    /** The address of the lesson's page: its course and the last part of its ID, under /lessons. */
    static String address(Lesson lesson) {
        return ADDRESS + lesson.course() + "/" + lesson.id().substring(lesson.id().lastIndexOf('/') + 1);
    }

    /** The learner's progress by item ID. */
    static Map<String, ItemSummary> byItem(List<ItemSummary> items) {
        return items.stream().collect(Collectors.toMap(ItemSummary::item, Function.identity()));
    }

    private static CourseEntry course(CourseProgress course, List<Lesson> lessons, Map<String, ItemSummary> summaries) {
        List<LessonEntry> entries = lessons.stream().filter(lesson -> lesson.course().equals(course.course()))
                .map(lesson -> new LessonEntry(lesson.title(), address(lesson), exercises(lesson, summaries)))
                .toList();
        return new CourseEntry(course.course(), course.itemsComplete(), course.itemsTotal(), entries);
    }

    private static ExerciseEntry exercise(CatalogItem exercise, int number, Map<String, ItemSummary> summaries) {
        State state = state(Optional.ofNullable(summaries.get(exercise.id())));
        return new ExerciseEntry(exercise.id(), number, exercise.finalProject(), state);
    }

    private static State state(Optional<ItemSummary> summary) {
        if (summary.isEmpty() || summary.get().attempts() == 0) {
            return State.NOT_STARTED;
        }
        return summary.get().complete() ? State.COMPLETE : State.IN_PROGRESS;
    }
}
