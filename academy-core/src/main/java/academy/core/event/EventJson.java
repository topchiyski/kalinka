package academy.core.event;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Turns events into one line of JSON and back (technical design 6.3). Parsing never throws for
 * bad content: it returns a {@link Parsed} that says what was wrong.
 */
public final class EventJson {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'")
            .withZone(ZoneOffset.UTC);

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    // 00:00 to 23:59; the pattern, not the formatter, decides, because the formatter would read 24:00.
    private static final Pattern HH_MM = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");

    private EventJson() {
    }

    /** The result of parsing one line. */
    public sealed interface Parsed {
        /** A valid event of a known type. */
        record Valid(Event event) implements Parsed {
        }

        /** Not a valid version 1 event: bad JSON, a missing or wrong field. */
        record Corrupt(String reason) implements Parsed {
        }

        /** A {@code v} higher than {@link Event#VERSION}. */
        record UnsupportedVersion(long version) implements Parsed {
        }

        /** A {@code type} this version does not know; skipped without a warning. */
        record UnknownType(String type) implements Parsed {
        }
    }

    /**
     * One line of JSON, without the line end. Fields come in a fixed order, {@code ts} always has
     * milliseconds, and a {@code test.finished} without an error writes {@code "error": null};
     * other absent optional fields are left out.
     */
    public static String write(Event event) {
        Objects.requireNonNull(event, "event");
        ObjectNode node = MAPPER.createObjectNode();
        Envelope envelope = event.envelope();
        node.put("v", envelope.version());
        node.put("id", envelope.id());
        node.put("ts", TS.format(envelope.ts()));
        node.put("type", event.type());
        node.put("source", envelope.source());
        node.put("session", envelope.session());
        switch (event) {
            case TestFinished finished -> writeTestFinished(node, finished);
            case LessonViewed viewed -> node.put("item", viewed.item());
            case PlanSet planSet -> writePlan(node, planSet.plan());
            case ProgressReset reset -> reset.archive().ifPresent(name -> node.put("archive", name));
        }
        return MAPPER.writeValueAsString(node);
    }

    private static void writePlan(ObjectNode node, WeeklyPlan plan) {
        switch (plan) {
            case Rhythm rhythm -> {
                ArrayNode days = node.putArray("days");
                rhythm.days().forEach(day -> days.add(day.name()));
                rhythm.time().ifPresent(at -> node.put("time", TIME.format(at)));
                node.put("zone", rhythm.zone().getId());
            }
            case NoPlan noPlan -> {
                // A line that set no plan is written back with the envelope only, as version 1 first wrote it.
            }
        }
    }

    private static void writeTestFinished(ObjectNode node, TestFinished finished) {
        node.put("item", finished.item());
        node.put("status", finished.status());
        node.put("durationMs", finished.durationMs());
        ArrayNode bugs = node.putArray("bugs");
        for (BugResult bug : finished.bugs()) {
            ObjectNode written = bugs.addObject();
            written.put("id", bug.id());
            written.put("verdict", bug.verdict().name());
            written.put("hidden", bug.hidden());
            if (bug.hint() != null) {
                written.put("hint", bug.hint());
            }
            if (bug.failure() != null) {
                written.put("failure", bug.failure());
            }
        }
        if (finished.error() == null) {
            node.putNull("error");
        } else {
            node.putObject("error").put("message", finished.error().message());
        }
    }

    /**
     * Parses one line (without its line end). Checks run in this order: JSON object, {@code v},
     * newer version, {@code type} (an unknown type is skipped before its other fields are read,
     * which is how fixture header lines are skipped), then {@code id}, the rest of the envelope
     * and the type's own fields. Unknown fields are ignored.
     */
    public static Parsed parse(String line) {
        JsonNode node;
        try {
            node = MAPPER.readTree(line);
        } catch (JacksonException _) {
            return new Parsed.Corrupt("not valid JSON");
        }
        if (node == null || !node.isObject()) {
            return new Parsed.Corrupt("not a JSON object");
        }
        JsonNode versionField = node.get("v");
        if (versionField == null || !versionField.isIntegralNumber()) {
            return new Parsed.Corrupt("missing or non-integer v");
        }
        if (!versionField.canConvertToLong()) {
            return new Parsed.UnsupportedVersion(Long.MAX_VALUE);
        }
        long version = versionField.longValue();
        if (version > Event.VERSION) {
            return new Parsed.UnsupportedVersion(version);
        }
        if (version < 1) {
            return new Parsed.Corrupt("v must be 1, was " + version);
        }
        Optional<String> typeField = text(node, "type");
        if (typeField.isEmpty()) {
            return new Parsed.Corrupt("missing type");
        }
        String type = typeField.get();
        if (!isKnown(type)) {
            return new Parsed.UnknownType(type);
        }
        try {
            return new Parsed.Valid(build(type, envelope(node), node));
        } catch (IllegalArgumentException invalid) {
            return new Parsed.Corrupt(invalid.getMessage());
        }
    }

    static boolean isKnown(String type) {
        return switch (type) {
            case TestFinished.TYPE, LessonViewed.TYPE, PlanSet.TYPE, ProgressReset.TYPE -> true;
            default -> false;
        };
    }

    private static Envelope envelope(JsonNode node) {
        String id = required(node, "id");
        String timestamp = required(node, "ts");
        Instant instant;
        try {
            instant = Instant.parse(timestamp);
        } catch (DateTimeParseException _) {
            throw new IllegalArgumentException("ts is not an ISO-8601 instant: " + timestamp);
        }
        return new Envelope(Event.VERSION, id, instant, required(node, "source"), required(node, "session"));
    }

    private static Event build(String type, Envelope envelope, JsonNode node) {
        return switch (type) {
            case TestFinished.TYPE -> new TestFinished(envelope, required(node, "item"), required(node, "status"),
                    durationMs(node), bugs(node), error(node).orElse(null));
            case LessonViewed.TYPE -> new LessonViewed(envelope, required(node, "item"));
            case PlanSet.TYPE -> new PlanSet(envelope, plan(node));
            default -> new ProgressReset(envelope, text(node, "archive").filter(name -> !name.isBlank()));
        };
    }

    private static WeeklyPlan plan(JsonNode node) {
        // Never throws: the plan's fields are optional in version 1, so a line without a valid plan reads as NoPlan.
        JsonNode days = node.get("days");
        JsonNode zone = node.get("zone");
        if (days == null && zone == null) {
            return new NoPlan(NoPlan.ENVELOPE_ONLY);
        }
        if (days == null || !days.isArray()) {
            return new NoPlan("days is not a list of day names");
        }
        List<DayOfWeek> parsedDays = new ArrayList<>();
        for (JsonNode day : days) {
            Optional<DayOfWeek> parsed = dayOfWeek(day);
            if (parsed.isEmpty()) {
                return new NoPlan(day + " is not a day name from MONDAY to SUNDAY");
            }
            if (parsedDays.contains(parsed.get())) {
                return new NoPlan(parsed.get() + " is listed twice");
            }
            parsedDays.add(parsed.get());
        }
        JsonNode time = node.get("time");
        if (time != null && !time.isNull() && !(time.isString() && HH_MM.matcher(time.stringValue()).matches())) {
            return new NoPlan("time " + time + " is not a time of day as HH:mm");
        }
        if (zone == null || !zone.isString() || zone.stringValue().isBlank()) {
            return new NoPlan("zone is missing or not a time zone name");
        }
        Optional<ZoneId> named = Rhythm.zoneNamed(zone.stringValue());
        if (named.isEmpty()) {
            return new NoPlan("zone " + zone.stringValue() + " is not a time zone name this version knows");
        }
        Optional<LocalTime> at = time == null || time.isNull()
                ? Optional.empty() : Optional.of(LocalTime.parse(time.stringValue(), TIME));
        return new Rhythm(parsedDays, at, named.get());
    }

    private static Optional<DayOfWeek> dayOfWeek(JsonNode day) {
        if (!day.isString()) {
            return Optional.empty();
        }
        try {
            return Optional.of(DayOfWeek.valueOf(day.stringValue()));
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }

    private static long durationMs(JsonNode node) {
        JsonNode duration = node.get("durationMs");
        if (duration == null || !duration.isIntegralNumber() || !duration.canConvertToLong()) {
            throw new IllegalArgumentException("missing or non-integer durationMs");
        }
        return duration.longValue();
    }

    private static List<BugResult> bugs(JsonNode node) {
        JsonNode entries = node.get("bugs");
        if (entries == null || !entries.isArray()) {
            throw new IllegalArgumentException("missing bugs array");
        }
        List<BugResult> bugs = new ArrayList<>();
        for (JsonNode entry : entries) {
            if (!entry.isObject()) {
                throw new IllegalArgumentException("a bug is not an object");
            }
            JsonNode hidden = entry.get("hidden");
            if (hidden == null || !hidden.isBoolean()) {
                throw new IllegalArgumentException("bug without a boolean hidden");
            }
            bugs.add(new BugResult(required(entry, "id"), verdict(required(entry, "verdict")),
                    hidden.booleanValue(), optional(entry, "hint").orElse(null),
                    optional(entry, "failure").orElse(null)));
        }
        return bugs;
    }

    private static Verdict verdict(String text) {
        try {
            return Verdict.valueOf(text);
        } catch (IllegalArgumentException _) {
            throw new IllegalArgumentException("unknown verdict " + text);
        }
    }

    private static Optional<ErrorInfo> error(JsonNode node) {
        JsonNode error = node.get("error");
        if (error == null || error.isNull()) {
            return Optional.empty();
        }
        if (!error.isObject()) {
            throw new IllegalArgumentException("error is neither null nor an object");
        }
        String message = text(error, "message")
                .orElseThrow(() -> new IllegalArgumentException("error without a message"));
        return Optional.of(new ErrorInfo(message));
    }

    private static String required(JsonNode node, String field) {
        return text(node, field).orElseThrow(() -> new IllegalArgumentException("missing " + field));
    }

    private static Optional<String> optional(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return Optional.empty();
        }
        if (!value.isString()) {
            throw new IllegalArgumentException(field + " is not a string");
        }
        return Optional.of(value.stringValue());
    }

    private static Optional<String> text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isString() ? Optional.of(value.stringValue()) : Optional.empty();
    }
}
