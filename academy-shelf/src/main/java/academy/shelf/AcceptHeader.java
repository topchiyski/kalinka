package academy.shelf;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Reads a request's Accept headers the way the Shelf's earlier web framework did. That way the Shelf gives the
 * same {@code 406}, Content-Type and bytes on any server; every Accept header counts, blank items are skipped, no
 * item means any type, and one item that does not parse makes the whole header unreadable, so nothing is acceptable.
 */
final class AcceptHeader {

    /** The Content-Type of a JSON body and the charset its bytes are written in. */
    record JsonType(String contentType, Charset charset) {

        // The charsets JSON is written in; US-ASCII is written as UTF-8, which covers it.
        private static final Set<String> WRITABLE = Set.of("UTF-8", "UTF-16BE", "UTF-16LE", "UTF-32BE", "UTF-32LE",
                "US-ASCII");

        private static Optional<JsonType> of(MediaType type) {
            Charset charset = type.charset().orElse(StandardCharsets.UTF_8);
            if (!WRITABLE.contains(charset.name())) {
                return Optional.empty();
            }
            Charset written = charset.name().equals("US-ASCII") ? StandardCharsets.UTF_8 : charset;
            return Optional.of(new JsonType(type.headerValue(), written));
        }

        /** The JSON, written in UTF-8, in this type's charset. */
        byte[] encode(byte[] utf8) {
            if (charset.equals(StandardCharsets.UTF_8)) {
                return utf8;
            }
            return new String(utf8, StandardCharsets.UTF_8).getBytes(charset);
        }
    }

    // Among the concrete types an answer can take: by quality, then more parameters; on a tie, the first.
    private static final Comparator<MediaType> MOST_SPECIFIC_FIRST = Comparator
            .comparingDouble(MediaType::quality).reversed()
            .thenComparing(type -> -type.parameters().size());

    // Empty when the header does not parse; otherwise at least one range.
    private final List<MediaType> ranges;

    private AcceptHeader(List<MediaType> ranges) {
        this.ranges = ranges;
    }

    static AcceptHeader of(ShelfRequest request) {
        List<MediaType> ranges = new ArrayList<>();
        for (String value : request.values("Accept")) {
            for (String item : items(value)) {
                if (item.isBlank()) {
                    continue;
                }
                Optional<MediaType> range = MediaType.parse(item);
                if (range.isEmpty()) {
                    return new AcceptHeader(List.of());
                }
                ranges.add(range.get());
            }
        }
        return new AcceptHeader(ranges.isEmpty() ? List.of(MediaType.parse("*/*").orElseThrow()) : List.copyOf(ranges));
    }

    /** Whether an endpoint that answers {@code application/json} may answer; otherwise {@code 406}. */
    boolean allowsJson() {
        return ranges.stream().anyMatch(MediaType::includesJson);
    }

    /**
     * The type of a successful JSON answer: the most specific {@code application/json} range the
     * client named, parameters included, or plain {@code application/json} for a wildcard. Empty
     * when that type names a charset JSON is not written in, which the earlier framework answered
     * with a bare {@code 500}.
     */
    Optional<JsonType> successType() {
        MediaType chosen = ranges.stream()
                .filter(MediaType::includesJson)
                .map(range -> range.isJson() ? range : MediaType.JSON.withQualityOf(range))
                .min(MOST_SPECIFIC_FIRST)
                .orElse(MediaType.JSON);
        return JsonType.of(chosen);
    }

    /**
     * The type of a routing error's body, or empty when the client gets the status alone. A routing error is a
     * missing path, a wrong method, an unacceptable or unreadable type, or a missing parameter; the status comes
     * alone when the client accepts no JSON type or names a charset JSON is not written in. A client that asks for
     * HTML gets JSON: the earlier framework sent an HTML page there, and the Shelf does not (a named difference,
     * recorded with the decision that made the Shelf framework-neutral).
     */
    Optional<JsonType> errorBodyType() {
        return ranges.stream()
                .flatMap(range -> errorBodyType(range).stream())
                .min(MOST_SPECIFIC_FIRST)
                .flatMap(JsonType::of);
    }

    private static Optional<MediaType> errorBodyType(MediaType range) {
        if (range.isJson() || range.isJsonSuffixed()) {
            return Optional.of(range);
        }
        if (range.includesJson() || range.asksForHtml()) {
            return Optional.of(MediaType.JSON.withQualityOf(range));
        }
        return Optional.empty();
    }

    // The comma-separated items of one header value; a comma inside quotes does not split.
    private static List<String> items(String value) {
        List<String> items = new ArrayList<>();
        boolean quoted = false;
        int start = 0;
        for (int position = 0; position < value.length(); position++) {
            char character = value.charAt(position);
            if (character == '"') {
                quoted = !quoted;
            } else if (character == '\\') {
                position++;
            } else if (character == ',' && !quoted) {
                items.add(value.substring(start, position));
                start = position + 1;
            }
        }
        items.add(value.substring(start));
        return items;
    }
}
