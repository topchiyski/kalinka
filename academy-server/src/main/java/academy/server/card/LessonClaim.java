package academy.server.card;

import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.progress.ItemEvidence;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One lesson on the skill card: its claim word for word, and the bugs its exercises caught. Only the lesson's own
 * exercises count: a bad and good example is a demonstration, a solution is never the learner's, and the final
 * project items have their own line.
 *
 * @param caught       bugs caught, summed over the exercises' best attempts
 * @param total        every planted bug of the exercises, the hidden ones included, from the catalog
 * @param hiddenCaught the best attempts caught every hidden bug
 * @param earned       every exercise has one attempt that caught all of its bugs, the hidden ones included
 */
public record LessonClaim(String lesson, String title, String claim, int caught, int total, boolean hiddenCaught,
                          boolean earned) {

    private static final String EXERCISE = "exercise";

    public LessonClaim {
        Objects.requireNonNull(lesson, "lesson");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(claim, "claim");
    }

    /** The lesson's line, from each exercise's evidence; an exercise never tried counts no bug caught. */
    static LessonClaim of(Lesson lesson, Map<String, ItemEvidence> evidence) {
        List<CatalogItem> exercises = lesson.items().stream()
                .filter(item -> item.type().equals(EXERCISE) && !item.finalProject()).toList();
        int caught = 0;
        int total = 0;
        boolean hiddenCaught = true;
        boolean earned = !exercises.isEmpty();
        for (CatalogItem exercise : exercises) {
            Bugs bugs = Bugs.of(exercise, evidence);
            caught += bugs.caught();
            total += exercise.total();
            hiddenCaught &= bugs.hiddenCaught();
            earned &= bugs.allCaughtAtOnce();
        }
        return new LessonClaim(lesson.id(), lesson.title(), lesson.claim(), caught, total, hiddenCaught, earned);
    }
}
