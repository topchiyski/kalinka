package academy.server.page;

import academy.server.catalog.CatalogItem;
import academy.server.catalog.Lesson;
import academy.server.page.LessonsModel.ExerciseEntry;
import academy.server.page.ResultsModel.BugEntry;
import academy.server.page.ResultsModel.BugVerdict;
import academy.server.page.ResultsModel.LastRun;
import academy.server.page.ResultsModel.LessonLink;
import academy.server.page.ResultsModel.RunState;
import academy.server.progress.BugView;
import academy.server.progress.ItemSummary;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Works out the Results page from the lessons of the clone and the learner's progress. */
final class ResultsModelBuilder {

    private static final String FAILED = "FAILED";
    private static final String ABORTED = "ABORTED";

    private ResultsModelBuilder() {
    }

    /** The last run of each item, in lesson and item order; an item no lesson of the clone holds comes last. */
    static ResultsModel build(List<Lesson> lessons, List<ItemSummary> items) {
        Map<String, ItemSummary> notPlaced = new LinkedHashMap<>();
        items.forEach(item -> notPlaced.put(item.item(), item));
        List<LastRun> runs = new ArrayList<>();
        for (Lesson lesson : lessons) {
            Optional<LessonLink> link =
                    Optional.of(new LessonLink(lesson.title(), LessonsModelBuilder.address(lesson)));
            List<ExerciseEntry> exercises = LessonsModelBuilder.exercises(lesson, Map.of());
            for (CatalogItem item : lesson.items()) {
                Optional.ofNullable(notPlaced.remove(item.id()))
                        .ifPresent(summary -> runs.add(lastRun(summary, link, number(exercises, item))));
            }
        }
        notPlaced.values().forEach(summary -> runs.add(lastRun(summary, Optional.empty(), Optional.empty())));
        return new ResultsModel(runs);
    }

    private static Optional<Integer> number(List<ExerciseEntry> exercises, CatalogItem item) {
        return exercises.stream().filter(exercise -> exercise.item().equals(item.id())).map(ExerciseEntry::number)
                .findFirst();
    }

    private static LastRun lastRun(ItemSummary summary, Optional<LessonLink> lesson, Optional<Integer> number) {
        RunState state = state(summary);
        List<BugEntry> bugs = state == RunState.GRADED
                ? summary.lastBugs().stream().map(ResultsModelBuilder::bug).toList()
                : List.of();
        return new LastRun(summary.item(), lesson, number, summary.attempts(), summary.lastStatus(), state, bugs);
    }

    // The rules of technical design 6.3: a run that failed on the bug-free Shelf reports no bug.
    private static RunState state(ItemSummary summary) {
        if (summary.lastStatus().equals(ABORTED)) {
            return RunState.ERRORED;
        }
        return summary.lastStatus().equals(FAILED) && summary.lastBugs().isEmpty()
                ? RunState.NOT_GRADED
                : RunState.GRADED;
    }

    private static BugEntry bug(BugView bug) {
        BugVerdict verdict = BugVerdict.valueOf(bug.verdict());
        Optional<String> hint = Optional.ofNullable(bug.hint())
                .filter(text -> verdict == BugVerdict.ESCAPED && !bug.hidden() && !text.isEmpty());
        return new BugEntry(bug.id(), verdict, bug.hidden(), hint);
    }
}
