package academy.server.progress;

import academy.core.event.LessonViewed;
import academy.core.event.NoPlan;
import academy.core.event.PlanSet;
import academy.core.event.TestFinished;
import academy.core.event.BugResult;
import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.catalog.LessonCatalog;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * The read model behind {@code GET /api/progress}: per item, the attempts and the latest {@code test.finished}, the
 * completion and catch counts per course from the lesson catalog, and the weekly rhythm. An old item ID that a
 * renamed item lists under {@code aliases} counts for the new item (TEST-CONDITION-API-10). Not thread-safe on
 * purpose: only the ingestor's single thread calls it, and readers get immutable {@link ProgressView} snapshots.
 */
public final class ReadModel {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'")
            .withZone(ZoneOffset.UTC);
    private static final String EXERCISE = "exercise";

    private final LessonCatalog catalog;
    private final Consumer<String> warnings;
    private final Map<String, ItemSummary> items = new TreeMap<>();
    private final Map<String, ItemAttempts> attempts = new HashMap<>();
    private final WeeklyRhythm rhythm = new WeeklyRhythm();
    private long events;

    public ReadModel(LessonCatalog catalog, Consumer<String> warnings) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.warnings = Objects.requireNonNull(warnings, "warnings");
    }

    /** Counts one more attempt for the event's item and returns the item's new summary. */
    public ItemSummary apply(TestFinished event) {
        String item = catalog.currentId(event.item());
        ItemSummary previous = items.get(item);
        long count = previous == null ? 1 : previous.attempts() + 1;
        ItemAttempts itemAttempts = attempts.computeIfAbsent(item, id -> new ItemAttempts());
        itemAttempts.add(event.bugs());
        List<BugView> bugs = event.bugs().stream().map(ReadModel::view).toList();
        ItemSummary summary = new ItemSummary(item, count, event.status(), bugs, event.id(),
                TS.format(event.envelope().ts()), itemAttempts.complete(), itemAttempts.firstAttempt());
        items.put(item, summary);
        events++;
        rhythm.practiced(event.envelope().ts());
        return summary;
    }

    /** An opened lesson counts as practice for the weekly rhythm. */
    public void apply(LessonViewed event) {
        rhythm.practiced(event.envelope().ts());
    }

    /** A {@code plan.set} line replaces the weekly plan; a line without a readable plan clears it, with one warning. */
    public void apply(PlanSet event) {
        if (event.plan() instanceof NoPlan none) {
            warnings.accept("plan.set " + event.id() + " is read as no plan: " + none.reason());
        }
        rhythm.planSet(event.envelope().ts(), event.plan());
    }

    /** {@code progress.reset}: back to the zero state, the weekly plan included, since it lived in the old log. */
    public void reset() {
        items.clear();
        attempts.clear();
        rhythm.clear();
        events = 0;
    }

    /** An immutable snapshot; the current week is the one that holds {@code now}. */
    public ProgressView view(Instant now, Optional<String> devProfile) {
        return new ProgressView(List.copyOf(items.values()), new ProgressView.Counts(events, items.size()), courses(),
                rhythm.view(now), devProfile);
    }

    /** An immutable snapshot of each attempted item's evidence for the skill card, by current item ID. */
    public Map<String, ItemEvidence> evidence() {
        Map<String, ItemEvidence> evidence = new HashMap<>();
        attempts.forEach((item, itemAttempts) -> evidence.put(item, itemAttempts.evidence(item)));
        return Map.copyOf(evidence);
    }

    private List<CourseProgress> courses() {
        Map<String, List<CatalogItem>> exercisesByCourse = new LinkedHashMap<>();
        for (Lesson lesson : catalog.lessons()) {
            List<CatalogItem> exercises =
                    exercisesByCourse.computeIfAbsent(lesson.course(), course -> new ArrayList<>());
            lesson.items().stream().filter(item -> item.type().equals(EXERCISE)).forEach(exercises::add);
        }
        List<CourseProgress> courses = new ArrayList<>();
        exercisesByCourse.forEach((course, exercises) -> courses.add(course(course, exercises)));
        return courses;
    }

    private CourseProgress course(String course, List<CatalogItem> exercises) {
        int complete = 0;
        Catch firstAttempt = Catch.NONE;
        Catch hiddenBugs = Catch.NONE;
        for (CatalogItem exercise : exercises) {
            ItemAttempts itemAttempts = attempts.get(exercise.id());
            if (itemAttempts != null) {
                complete += itemAttempts.complete() ? 1 : 0;
                firstAttempt = firstAttempt.plus(itemAttempts.firstAttempt());
                hiddenBugs = hiddenBugs.plus(itemAttempts.bestHiddenCaught());
            }
        }
        return new CourseProgress(course, complete, exercises.size(), firstAttempt, hiddenBugs);
    }

    private static BugView view(BugResult bug) {
        return new BugView(bug.id(), bug.verdict().name(), bug.hidden(), bug.hint());
    }
}
