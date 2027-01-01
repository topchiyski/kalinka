package academy.server.card;

import academy.core.event.Envelope;
import academy.core.event.Event;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.core.event.Verdict;
import academy.server.catalog.CatalogItem;
import academy.server.catalog.LessonCatalog;
import academy.server.progress.ReadModel;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * The fixture learners of the skill card's documented example, as {@code test.finished} events on the real course
 * catalog. Learner A earned lessons 01, 03 and 08 (08 by exercise 1 alone), missed lesson 02's hidden bug and
 * caught 6 of the final project's 13 bugs; learner B is learner A who then caught all 13.
 */
final class FixtureLearners {

    static final LessonCatalog COURSE = LessonCatalog.read(Path.of("").toAbsolutePath(), warning -> { });

    private static final String LESSON_08 = "rest-assured/08-maintainable-suites-and-final-project/";

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    private FixtureLearners() {
    }

    static ReadModel newLearner() {
        return new ReadModel(COURSE, warning -> { });
    }

    static ReadModel learnerA() {
        ReadModel model = newLearner();
        model.apply(attempt("rest-assured/01-first-request/exercise-1", Verdict.CAUGHT, Verdict.CAUGHT));
        model.apply(attempt("rest-assured/02-response-bodies/exercise-1", Verdict.CAUGHT, Verdict.ESCAPED));
        model.apply(attempt("rest-assured/03-collections-and-pagination/exercise-1", Verdict.CAUGHT, Verdict.CAUGHT));
        model.apply(attempt(LESSON_08 + "exercise-1", Verdict.CAUGHT, Verdict.CAUGHT));
        model.apply(finalProject(LESSON_08 + "exercise-2", 4));
        model.apply(finalProject(LESSON_08 + "exercise-3", 2));
        return model;
    }

    static ReadModel learnerB() {
        ReadModel model = learnerA();
        model.apply(finalProject(LESSON_08 + "exercise-3", 5));
        model.apply(finalProject(LESSON_08 + "exercise-4", 4));
        return model;
    }

    /** An attempt at an exercise with 3 visible bugs and 1 hidden: one verdict for the 3, another for the 1. */
    static TestFinished attempt(String item, Verdict visible, Verdict hidden) {
        List<BugResult> bugs = new ArrayList<>(visible(visible, 3));
        bugs.add(new BugResult("h1", hidden, true, null, null));
        return finished(item, bugs);
    }

    /** A final project attempt: as many hidden bugs as the catalog gives the item, the first {@code caught} caught. */
    static TestFinished finalProject(String item, int caught) {
        List<BugResult> bugs = new ArrayList<>();
        for (int bug = 1; bug <= bugsOf(item); bug++) {
            Verdict verdict = bug <= caught ? Verdict.CAUGHT : Verdict.ESCAPED;
            bugs.add(new BugResult("c" + bug, verdict, true, null, null));
        }
        return finished(item, bugs);
    }

    private static int bugsOf(String item) {
        return COURSE.lessons().stream().flatMap(lesson -> lesson.items().stream())
                .filter(catalogItem -> catalogItem.id().equals(item)).mapToInt(CatalogItem::total).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The course catalog has no item " + item));
    }

    static List<BugResult> visible(Verdict verdict, int count) {
        List<BugResult> bugs = new ArrayList<>();
        for (int bug = 1; bug <= count; bug++) {
            bugs.add(new BugResult("v" + bug, verdict, false, null, null));
        }
        return bugs;
    }

    static TestFinished finished(String item, List<BugResult> bugs) {
        return new TestFinished(new Envelope(Event.VERSION, Event.newId(), NOW, "ide", "test-session"), item,
                "FAILED", 100, bugs, null);
    }
}
