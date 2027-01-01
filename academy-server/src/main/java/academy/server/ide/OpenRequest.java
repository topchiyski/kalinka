package academy.server.ide;

import tools.jackson.databind.JsonNode;

import java.util.Objects;
import java.util.Optional;

/**
 * The body of {@code POST /api/ide/open}: {@code {"course":"rest-assured","file":"<path in the course>","line":12,
 * "ide":"intellij"}}, with {@code ide} optional. Reading it never fails: a missing or wrong value reads as one the
 * checks refuse, an empty text or line 0.
 *
 * @param course the course ID as the lesson catalog knows it
 * @param file   the requested path, relative to the course folder, not yet checked
 * @param line   the requested line, or 0 when the body holds no whole number for it
 * @param ide    the short name of the IDE the request names, when it names one
 */
public record OpenRequest(String course, String file, int line, Optional<String> ide) {

    public OpenRequest {
        Objects.requireNonNull(course, "course");
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(ide, "ide");
    }

    /** The request in {@code body}; Spring answers a missing body itself and gives a body of null as a null node. */
    static OpenRequest from(JsonNode body) {
        JsonNode ide = body.path("ide");
        return new OpenRequest(text(body.path("course")), text(body.path("file")), line(body.path("line")),
                ide.isString() ? Optional.of(ide.stringValue()) : Optional.empty());
    }

    private static String text(JsonNode field) {
        return field.isString() ? field.stringValue() : "";
    }

    private static int line(JsonNode field) {
        return field.isInt() ? field.intValue() : 0;
    }
}
