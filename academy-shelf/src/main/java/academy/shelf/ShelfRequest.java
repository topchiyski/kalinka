package academy.shelf;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * One HTTP request to the Shelf, as any HTTP server can hand it over. It holds the method, the path as the client
 * sent it (still percent-encoded, path parameters such as {@code ;x=y} included, no query), the raw query string
 * ({@code ""} when there is none), every header and the body, and reads them the way the Shelf's earlier web
 * framework did, so the Shelf answers the same on any server.
 */
public record ShelfRequest(String method, String path, String query, Map<String, List<String>> headers, byte[] body) {

    private static final String FORM = "application/x-www-form-urlencoded";

    /**
     * Header names are kept in lower case, since HTTP compares them without case; the values of
     * one name keep their order.
     */
    public ShelfRequest {
        SortedMap<String, List<String>> byName = new TreeMap<>();
        headers.forEach((name, values) -> byName.merge(name.toLowerCase(Locale.ROOT), List.copyOf(values),
                (first, more) -> Stream.concat(first.stream(), more.stream()).toList()));
        headers = Collections.unmodifiableSortedMap(byName);
        body = body.clone();
    }

    @Override
    public byte[] body() {
        return body.clone();
    }

    /** The first value of a header, as a servlet's {@code getHeader} returns it. */
    Optional<String> header(String name) {
        return values(name).stream().findFirst();
    }

    /** Every value of a header, in the order they arrived; empty when it is absent. */
    List<String> values(String name) {
        return headers.getOrDefault(name.toLowerCase(Locale.ROOT), List.of());
    }

    /**
     * The path's segments as a path pattern matches them: split on {@code /} with empty segments
     * kept, path parameters dropped, each segment percent-decoded as UTF-8. {@code /shelf/books/%31;x=y}
     * gives {@code ["", "shelf", "books", "1"]}.
     */
    List<String> segments() {
        return Arrays.stream(path.split("/", -1))
                .map(segment -> segment.split(";", 2)[0])
                .map(segment -> percentDecoded(segment).orElse(segment))
                .toList();
    }

    /**
     * One query parameter, parsed as a servlet container parses the query. {@code +} is a space, {@code %XX} is
     * UTF-8, {@code ?item} has the value {@code ""}, and a repeated parameter is joined with commas, as a single
     * {@code String} parameter binds it. A pair that does not decode, or that has an empty name, makes the
     * container refuse the whole query, so then no parameter has a value.
     */
    Optional<String> parameter(String name) {
        List<String> values = new ArrayList<>();
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            String[] nameAndValue = pair.split("=", 2);
            Optional<String> pairName = percentDecoded(nameAndValue[0].replace('+', ' '))
                    .filter(decoded -> !decoded.isEmpty());
            String rawValue = nameAndValue.length > 1 ? nameAndValue[1] : "";
            Optional<String> pairValue = percentDecoded(rawValue.replace('+', ' '));
            if (pairName.isEmpty() || pairValue.isEmpty()) {
                return Optional.empty();
            }
            if (pairName.get().equals(name)) {
                values.add(pairValue.get());
            }
        }
        return values.isEmpty() ? Optional.empty() : Optional.of(String.join(",", values));
    }

    /** Whether a body could be read: there is no Content-Type, or it parses and its charset is known. */
    boolean hasReadableContentType() {
        return header("Content-Type").map(MediaType::parse).map(Optional::isPresent).orElse(true);
    }

    /**
     * The body as text, in the charset the Content-Type names, UTF-8 otherwise. The earlier
     * framework never read a form post's body as sent when the request had no query: it rebuilt
     * the body from the parsed form parameters ({@code name=value&...}), which is never a JSON
     * object, so here that body is empty.
     */
    String bodyText() {
        if (isFormPostWithoutQuery()) {
            return "";
        }
        return new String(body, contentType().flatMap(MediaType::charset).orElse(StandardCharsets.UTF_8));
    }

    /**
     * An absolute URL on this server for {@code path}, from the Host the request came to (FUNCTIONAL-REQUIREMENT-20).
     */
    URI absoluteUrl(String path) {
        String host = header("Host").orElseThrow(() -> new IllegalStateException(
                "a request without a Host header has no absolute URL; the localhost guard refuses such a request"));
        return URI.create("http://" + host + path);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ShelfRequest that
                && method.equals(that.method) && path.equals(that.path) && query.equals(that.query)
                && headers.equals(that.headers) && Arrays.equals(body, that.body);
    }

    @Override
    public int hashCode() {
        return Objects.hash(method, path, query, headers, Arrays.hashCode(body));
    }

    @Override
    public String toString() {
        String target = path + (query.isEmpty() ? "" : "?" + query);
        return method + " " + target + " " + headers + " (" + body.length + " bytes)";
    }

    private Optional<MediaType> contentType() {
        return header("Content-Type").flatMap(MediaType::parse);
    }

    private boolean isFormPostWithoutQuery() {
        return method.equals("POST") && query.isEmpty()
                && header("Content-Type").filter(type -> type.contains(FORM)).isPresent();
    }

    // Percent-decoded as UTF-8; empty when an escape is cut short, not hexadecimal, or not UTF-8.
    private static Optional<String> percentDecoded(String text) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int position = 0;
        while (position < text.length()) {
            int codePoint = text.codePointAt(position);
            if (codePoint != '%') {
                bytes.writeBytes(Character.toString(codePoint).getBytes(StandardCharsets.UTF_8));
                position += Character.charCount(codePoint);
                continue;
            }
            if (position + 2 >= text.length()) {
                return Optional.empty();
            }
            int high = Character.digit(text.charAt(position + 1), 16);
            int low = Character.digit(text.charAt(position + 2), 16);
            if (high < 0 || low < 0) {
                return Optional.empty();
            }
            bytes.write(high * 16 + low);
            position += 3;
        }
        try {
            return Optional.of(StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes.toByteArray())).toString());
        } catch (CharacterCodingException _) {
            return Optional.empty();
        }
    }
}
