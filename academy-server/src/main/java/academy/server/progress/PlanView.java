package academy.server.progress;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The learner's weekly rhythm in the progress view. It counts the weeks kept, never consecutive weeks, and no field
 * names a week that was not kept.
 *
 * @param days      the planned days of the week
 * @param time      the planned time of day as HH:mm, left out when the learner gave none
 * @param zone      the time zone the days and weeks are counted in
 * @param thisWeek  the current week so far
 * @param weeksKept weeks whose practice days reached the plan in force at the start of the week
 */
@JsonInclude(JsonInclude.Include.NON_ABSENT)
public record PlanView(List<DayOfWeek> days, Optional<String> time, String zone, ThisWeek thisWeek, int weeksKept) {

    public PlanView {
        days = List.copyOf(days);
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(thisWeek, "thisWeek");
    }
}
