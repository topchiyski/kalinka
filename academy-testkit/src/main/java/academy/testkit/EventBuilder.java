package academy.testkit;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Fluent builder for event log lines as JSON text (technical design 6.3). It deliberately does
 * not use academy-core types: academy-core's tests depend on this module, so the reverse would be
 * a reactor cycle. Every builder starts from a valid version 1 event; {@link #with} and
 * {@link #without} make broken ones.
 *
 * <pre>{@code
 * String line = EventBuilder.testFinished("rest-assured/01-first-request/exercise-1")
 *         .bug("bug-a", "CAUGHT", false, null).json();
 * }</pre>
 */
public final class EventBuilder {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final ObjectNode node;

    private EventBuilder(String type) {
        node = MAPPER.createObjectNode();
        node.put("v", 1);
        node.put("id", UUID.randomUUID().toString());
        node.put("ts", "2026-11-16T10:15:02.123Z");
        node.put("type", type);
        node.put("source", "ide");
        node.put("session", "test-session");
    }

    /** A passing {@code test.finished} with no bugs and {@code "error": null}. */
    public static EventBuilder testFinished(String item) {
        EventBuilder builder = new EventBuilder("test.finished");
        builder.node.put("item", item);
        builder.node.put("status", "PASSED");
        builder.node.put("durationMs", 412);
        builder.node.putArray("bugs");
        builder.node.putNull("error");
        return builder;
    }

    /** A {@code lesson.viewed} for this item. */
    public static EventBuilder lessonViewed(String item) {
        EventBuilder builder = new EventBuilder("lesson.viewed");
        builder.node.put("item", item);
        return builder;
    }

    /** A {@code plan.set} with the envelope only; add its fields with {@link #with}. */
    public static EventBuilder planSet() {
        return new EventBuilder("plan.set");
    }

    /** A {@code progress.reset}. */
    public static EventBuilder progressReset() {
        return new EventBuilder("progress.reset");
    }

    /** Any type, for example an unknown one. */
    public static EventBuilder ofType(String type) {
        return new EventBuilder(type);
    }

    /** Sets the event ID, for example to repeat one. */
    public EventBuilder id(String id) {
        node.put("id", id);
        return this;
    }

    /** Sets the schema version, written as {@code v}. */
    public EventBuilder version(int version) {
        node.put("v", version);
        return this;
    }

    /** Adds a bug; {@code hint} null leaves the field out. */
    public EventBuilder bug(String id, String verdict, boolean hidden, String hint) {
        if (!node.has("bugs")) {
            node.putArray("bugs");
        }
        ObjectNode bug = node.withArray("bugs").addObject();
        bug.put("id", id);
        bug.put("verdict", verdict);
        bug.put("hidden", hidden);
        if (hint != null) {
            bug.put("hint", hint);
        }
        return this;
    }

    /** Sets the failure to one with this message. */
    public EventBuilder error(String message) {
        node.putObject("error").put("message", message);
        return this;
    }

    /** Sets any field to a string. */
    public EventBuilder with(String field, String value) {
        node.put(field, value);
        return this;
    }

    /** Changes the JSON tree directly. */
    public EventBuilder with(Consumer<ObjectNode> change) {
        change.accept(node);
        return this;
    }

    /** Removes a field. */
    public EventBuilder without(String field) {
        node.remove(field);
        return this;
    }

    /** The event ID. */
    public String id() {
        return node.get("id").stringValue();
    }

    /** One line of JSON, without the line end. */
    public String json() {
        return MAPPER.writeValueAsString(node);
    }

    /** The JSON line, so parameterized test names show the event. */
    @Override
    public String toString() {
        return json();
    }
}
