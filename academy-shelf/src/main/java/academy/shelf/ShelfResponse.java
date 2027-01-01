package academy.shelf;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.Optional;
import java.util.SequencedMap;

/**
 * The Shelf's whole answer to one request: the status, the headers in the order they are sent, and the body.
 * An HTTP server writes it as it is and adds only what HTTP itself needs, such as the body's length; it never
 * changes a status, a header or a byte.
 */
public record ShelfResponse(int status, SequencedMap<String, String> headers, byte[] body) {

    private static final String CONTENT_TYPE = "Content-Type";

    public ShelfResponse {
        headers = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(headers));
        body = body.clone();
    }

    /** A response with no headers and no body, such as {@code 204}. */
    static ShelfResponse empty(int status) {
        return new ShelfResponse(status, new LinkedHashMap<>(), new byte[0]);
    }

    /** A response whose body has this media type. */
    static ShelfResponse of(int status, String contentType, byte[] body) {
        return empty(status).withHeader(CONTENT_TYPE, contentType).withBody(body);
    }

    @Override
    public byte[] body() {
        return body.clone();
    }

    Optional<String> header(String name) { // read by the tests only: they check answers through it
        return Optional.ofNullable(headers.get(name));
    }

    /** The body read as UTF-8, the charset of every Shelf body unless the client names another. */
    String bodyText() {
        return new String(body, StandardCharsets.UTF_8);
    }

    /** This response with one more header, sent after the ones it has. */
    ShelfResponse withHeader(String name, String value) {
        SequencedMap<String, String> more = new LinkedHashMap<>(headers);
        more.put(name, value);
        return new ShelfResponse(status, more, body);
    }

    /** This response with one more header, sent before the ones it has. */
    ShelfResponse withFirstHeader(String name, String value) {
        SequencedMap<String, String> more = new LinkedHashMap<>(headers);
        more.putFirst(name, value);
        return new ShelfResponse(status, more, body);
    }

    /** The answer to HEAD: the same status and headers, no body. */
    ShelfResponse withoutBody() {
        return withBody(new byte[0]);
    }

    private ShelfResponse withBody(byte[] newBody) {
        return new ShelfResponse(status, headers, newBody);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ShelfResponse that
                && status == that.status && headers.equals(that.headers) && Arrays.equals(body, that.body);
    }

    @Override
    public int hashCode() {
        return Objects.hash(status, headers, Arrays.hashCode(body));
    }

    @Override
    public String toString() {
        return status + " " + headers + " " + bodyText();
    }
}
