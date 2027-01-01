package academy.server.progress;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The answer of {@code GET /api/progress}, version 1 (contracts/progress-v1.schema.json). It extends the v0 answer,
 * whose fields keep their names and meaning; its zero state starts with
 * <code>{"items":[],"counts":{"events":0,"items":0},</code> (an opening without its closing brace, so not a
 * {@code @code} tag). Absent values are left out, so the answer never holds a null.
 *
 * @param items      one summary per item, sorted by item ID
 * @param counts     totals since the last reset
 * @param courses    one entry per course in the clone
 * @param plan       the weekly rhythm, left out when the learner has none
 * @param devProfile the academy home path, left out for the default home
 */
@JsonInclude(JsonInclude.Include.NON_ABSENT)
public record ProgressView(List<ItemSummary> items, Counts counts, List<CourseProgress> courses,
                           Optional<PlanView> plan, Optional<String> devProfile) {

    public ProgressView {
        items = List.copyOf(items);
        Objects.requireNonNull(counts, "counts");
        courses = List.copyOf(courses);
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(devProfile, "devProfile");
    }

    /**
     * The totals since the last reset.
     *
     * @param events {@code test.finished} events since the last reset
     * @param items  items with at least one of them
     */
    public record Counts(long events, long items) {
    }
}
