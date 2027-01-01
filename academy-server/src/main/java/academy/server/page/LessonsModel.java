package academy.server.page;

import java.util.List;
import java.util.Objects;

/**
 * The Lessons page (TEST-CONDITION-CONTRACT-08, TEST-CONDITION-CONTRACT-09): each course's counts, its lessons in
 * order, and the state of each exercise. It holds no word of its own; the page reads every word by the keys it holds.
 *
 * @param courses the courses of the clone, in catalog order
 */
record LessonsModel(List<CourseEntry> courses) {

    LessonsModel {
        courses = List.copyOf(courses);
    }

    /**
     * One course: its two counts, exactly as the progress answer holds them, and its lessons.
     *
     * @param course        the course ID, from the lessons' front-matter
     * @param itemsComplete the course's exercises with an attempt that caught every visible bug
     * @param itemsTotal    the course's exercises
     * @param lessons       the course's lessons, in order
     */
    record CourseEntry(String course, int itemsComplete, int itemsTotal, List<LessonEntry> lessons) {

        CourseEntry {
            Objects.requireNonNull(course, "course");
            lessons = List.copyOf(lessons);
        }
    }

    /**
     * One lesson as the list shows it.
     *
     * @param title     the lesson's title, from its front-matter
     * @param address   the address of the lesson's page
     * @param exercises the lesson's exercises, in front-matter order
     */
    record LessonEntry(String title, String address, List<ExerciseEntry> exercises) {

        LessonEntry {
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(address, "address");
            exercises = List.copyOf(exercises);
        }
    }

    /**
     * One exercise: the page names it by its number among the lesson's exercises, never by its ID.
     *
     * @param item         the exercise's ID
     * @param number       its position among the lesson's exercises, from 1
     * @param finalProject whether it belongs to the course's final project
     * @param state        what the learner's runs have done with it so far
     */
    record ExerciseEntry(String item, int number, boolean finalProject, State state) {

        ExerciseEntry {
            Objects.requireNonNull(item, "item");
            Objects.requireNonNull(state, "state");
        }
    }

    /** The state of an exercise, worked out in Java from its attempts and its complete flag. */
    enum State {
        NOT_STARTED("state.not-started"),
        IN_PROGRESS("state.in-progress"),
        COMPLETE("state.complete");

        private final String words;

        State(String words) {
            this.words = words;
        }

        /** The key of the state's words in messages.properties. */
        public String words() {
            return words;
        }
    }
}
