package academy.server.progress;

import academy.core.event.Rhythm;
import tools.jackson.databind.JsonNode;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The body of {@code POST /api/plan}: {@code {"days":[...], "time":"HH:mm", "zone":"<IANA name>"}}. The time is
 * optional, and a plan with no days clears the rhythm and needs no zone.
 */
final class PlanRequest {

    private static final Pattern TIME = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");
    // The zone of a cleared plan, which counts no days.
    private static final ZoneId NO_ZONE = ZoneId.of("UTC");

    private PlanRequest() {
    }

    /** The first thing wrong with the body, as the message the learner sees; empty when the body is a valid plan. */
    static Optional<String> problem(JsonNode body) {
        JsonNode days = body.path("days");
        JsonNode zone = body.path("zone");
        if (!days.isArray() || (!days.isEmpty() && !zone.isString()) || (!zone.isMissingNode() && !zone.isString())) {
            return Optional.of(ProgressMessages.PLAN_FIELDS);
        }
        Set<DayOfWeek> seen = new HashSet<>();
        for (JsonNode day : days) {
            Optional<DayOfWeek> named = dayOf(day);
            if (named.isEmpty()) {
                return Optional.of(ProgressMessages.notADay(day.isString() ? day.stringValue() : day.toString()));
            }
            if (!seen.add(named.get())) {
                return Optional.of(ProgressMessages.listedTwice(named.get()));
            }
        }
        JsonNode time = body.path("time");
        if (!time.isMissingNode() && !(time.isString() && TIME.matcher(time.stringValue()).matches())) {
            return Optional.of(ProgressMessages.notATime(time.isString() ? time.stringValue() : time.toString()));
        }
        if (zone.isString() && Rhythm.zoneNamed(zone.stringValue()).isEmpty()) {
            return Optional.of(ProgressMessages.notAZone(zone.stringValue()));
        }
        return Optional.empty();
    }

    /** The rhythm of a body that {@link #problem} found nothing wrong with. */
    static Rhythm rhythm(JsonNode body) {
        List<DayOfWeek> days = new ArrayList<>();
        body.path("days").forEach(day -> days.add(dayOf(day).orElseThrow()));
        JsonNode time = body.path("time");
        Optional<LocalTime> at = time.isString() ? Optional.of(LocalTime.parse(time.stringValue())) : Optional.empty();
        JsonNode zone = body.path("zone");
        return new Rhythm(days, at, zone.isString() ? Rhythm.zoneNamed(zone.stringValue()).orElseThrow() : NO_ZONE);
    }

    private static Optional<DayOfWeek> dayOf(JsonNode day) {
        if (!day.isString()) {
            return Optional.empty();
        }
        for (DayOfWeek name : DayOfWeek.values()) {
            if (name.name().equals(day.stringValue())) {
                return Optional.of(name);
            }
        }
        return Optional.empty();
    }
}
