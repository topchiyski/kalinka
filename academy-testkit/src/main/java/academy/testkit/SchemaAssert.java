package academy.testkit;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * JSON Schema assertions against {@code contracts/event-v1.schema.json} (JSON Schema 2020-12),
 * found from the repository root, so Java and TypeScript tests share one contract.
 */
public final class SchemaAssert {

    /** Repository-relative path of the event contract. */
    public static final String EVENT_SCHEMA = "contracts/event-v1.schema.json";

    private static volatile Schema eventSchema;

    private SchemaAssert() {
    }

    /** Fails with every schema error when {@code json} is not a valid version 1 event. */
    public static void assertValidEvent(String json) {
        List<String> errors = eventErrors(json);
        if (!errors.isEmpty()) {
            throw new AssertionError("Not a valid event per " + EVENT_SCHEMA + ": " + errors + "\n" + json);
        }
    }

    /** Fails when {@code json} is a valid version 1 event. */
    public static void assertInvalidEvent(String json) {
        if (eventErrors(json).isEmpty()) {
            throw new AssertionError("Expected a schema error from " + EVENT_SCHEMA + ", but this is valid:\n" + json);
        }
    }

    /** The schema errors for {@code json}; empty when it is valid. */
    public static List<String> eventErrors(String json) {
        return schema().validate(json, InputFormat.JSON).stream().map(Error::toString).toList();
    }

    private static Schema schema() {
        Schema schema = eventSchema;
        if (schema == null) {
            Path file = RepoRoot.find().resolve(EVENT_SCHEMA);
            try {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                        .getSchema(text, InputFormat.JSON);
            } catch (IOException unreadable) {
                throw new UncheckedIOException("Cannot read " + file, unreadable);
            }
            eventSchema = schema;
        }
        return schema;
    }
}
