package academy.server.progress;

import java.util.Objects;

/**
 * One course in the progress view, over its exercises, the final project included.
 *
 * @param course        course ID, for example {@code rest-assured}
 * @param itemsComplete exercises with an attempt that caught every visible bug
 * @param itemsTotal    the course's exercises, from the lessons' front-matter
 * @param firstAttempt  visible bugs caught by each exercise's first attempt, summed
 * @param hiddenBugs    hidden bugs caught by each exercise's best attempt, summed
 */
public record CourseProgress(String course, int itemsComplete, int itemsTotal, Catch firstAttempt, Catch hiddenBugs) {

    public CourseProgress {
        Objects.requireNonNull(course, "course");
        Objects.requireNonNull(firstAttempt, "firstAttempt");
        Objects.requireNonNull(hiddenBugs, "hiddenBugs");
    }
}
