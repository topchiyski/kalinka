package academy.server.progress;

import academy.core.event.NoPlan;
import academy.core.event.Rhythm;
import academy.core.event.WeeklyPlan;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * The weekly rhythm since the last reset (TEST-CONDITION-API-09). Days and ISO weeks are counted in the time zone of
 * the learner's latest plan. A week is kept when its practice days, any days of the week, reach the days of the plan in
 * force at the start of the week; a week with no plan in force at its start is never counted, and a week that is not
 * kept is not counted at all. Only the ingest thread changes it.
 */
final class WeeklyRhythm {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    // One plan.set line; an empty plan clears the rhythm.
    private record Change(Instant at, Optional<Rhythm> rhythm) {
    }

    private final List<Change> changes = new ArrayList<>();
    private final List<Instant> practice = new ArrayList<>();

    void planSet(Instant at, WeeklyPlan plan) {
        Optional<Rhythm> rhythm = switch (plan) {
            case Rhythm chosen -> chosen.days().isEmpty() ? Optional.empty() : Optional.of(chosen);
            case NoPlan noPlan -> Optional.empty();
        };
        changes.add(new Change(at, rhythm));
    }

    void practiced(Instant at) {
        practice.add(at);
    }

    void clear() {
        changes.clear();
        practice.clear();
    }

    Optional<PlanView> view(Instant now) {
        if (changes.isEmpty() || changes.getLast().rhythm().isEmpty()) {
            return Optional.empty();
        }
        Rhythm current = changes.getLast().rhythm().get();
        ZoneId zone = current.zone();
        Map<LocalDate, Set<LocalDate>> practiceDaysByWeek = practiceDaysByWeek(zone);
        LocalDate thisWeek = weekOf(now.atZone(zone).toLocalDate());
        ThisWeek week = new ThisWeek(current.days().size(), practiceDaysByWeek.getOrDefault(thisWeek, Set.of()).size());
        return Optional.of(new PlanView(current.days(), current.time().map(TIME::format), zone.getId(), week,
                weeksKept(practiceDaysByWeek, thisWeek, zone)));
    }

    private Map<LocalDate, Set<LocalDate>> practiceDaysByWeek(ZoneId zone) {
        Map<LocalDate, Set<LocalDate>> days = new TreeMap<>();
        for (Instant at : practice) {
            LocalDate day = at.atZone(zone).toLocalDate();
            days.computeIfAbsent(weekOf(day), monday -> new HashSet<>()).add(day);
        }
        return days;
    }

    private int weeksKept(Map<LocalDate, Set<LocalDate>> practiceDaysByWeek, LocalDate thisWeek, ZoneId zone) {
        int kept = 0;
        for (Map.Entry<LocalDate, Set<LocalDate>> week : practiceDaysByWeek.entrySet()) {
            int planned = plannedDaysAtTheStartOf(week.getKey(), zone);
            if (!week.getKey().isAfter(thisWeek) && planned > 0 && week.getValue().size() >= planned) {
                kept++;
            }
        }
        return kept;
    }

    private int plannedDaysAtTheStartOf(LocalDate monday, ZoneId zone) {
        Instant start = monday.atStartOfDay(zone).toInstant();
        Optional<Change> inForce = Optional.empty();
        for (Change change : changes) {
            // The latest plan set at or before the start; lines from two writers may be out of time order.
            if (!change.at().isAfter(start) && (inForce.isEmpty() || !change.at().isBefore(inForce.get().at()))) {
                inForce = Optional.of(change);
            }
        }
        return inForce.flatMap(Change::rhythm).map(rhythm -> rhythm.days().size()).orElse(0);
    }

    private static LocalDate weekOf(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
