package academy.server.card;

import java.util.List;

/**
 * The course total on the skill card: the lessons' exercises and the final project together.
 *
 * @param caught        bugs caught over every counted item's best attempt
 * @param total         every planted bug of the counted items, from the catalog
 * @param lessonsEarned lessons whose claim is earned
 */
public record CourseTotal(int caught, int total, int lessonsEarned) {

    static CourseTotal of(List<LessonClaim> lessons, FinalProject finalProject) {
        int caught = finalProject.caught();
        int total = finalProject.total();
        int lessonsEarned = 0;
        for (LessonClaim lesson : lessons) {
            caught += lesson.caught();
            total += lesson.total();
            lessonsEarned += lesson.earned() ? 1 : 0;
        }
        return new CourseTotal(caught, total, lessonsEarned);
    }
}
