package academy.core.event;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The weekly rhythm a learner chose: the days, an optional time of day and the learner's time zone, in which
 * the days and weeks are counted. An empty list of days clears the plan.
 *
 * @param days the days of the week, each at most once, possibly none
 * @param time the time of day, to the minute, if the learner gave one
 * @param zone the learner's time zone
 */
public record Rhythm(List<DayOfWeek> days, Optional<LocalTime> time, ZoneId zone) implements WeeklyPlan {

    public Rhythm {
        if (days == null) {
            throw new IllegalArgumentException("days is required, possibly empty");
        }
        days = List.copyOf(days);
        Set<DayOfWeek> seen = new HashSet<>();
        for (DayOfWeek day : days) {
            if (!seen.add(day)) {
                throw new IllegalArgumentException(day + " is listed twice");
            }
        }
        if (time == null) {
            throw new IllegalArgumentException("time is required, possibly empty");
        }
        time = time.map(at -> at.truncatedTo(ChronoUnit.MINUTES));
        if (zone == null) {
            throw new IllegalArgumentException("zone is required");
        }
        if (zoneNamed(zone.getId()).isEmpty()) {
            throw new IllegalArgumentException(zone.getId() + " is an offset or a name this Java does not list, "
                    + "so the event log could not read it back; use a region name such as Europe/Sofia");
        }
    }

    /**
     * The zone a plan may name: a region name this Java lists, such as Europe/Sofia, never an offset such as +02:00.
     * The plan endpoint and the event reader both use this one rule, so a plan the server stores is read back.
     */
    public static Optional<ZoneId> zoneNamed(String name) {
        return ZoneId.getAvailableZoneIds().contains(name) ? Optional.of(ZoneId.of(name)) : Optional.empty();
    }
}
