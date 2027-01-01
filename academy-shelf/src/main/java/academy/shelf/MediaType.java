package academy.shelf;

import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * One media type or media range, such as {@code application/json;charset=UTF-8} or {@code text/*;q=0.5}. It is
 * parsed by the grammar of the Shelf's earlier web framework, so a header that framework refused is refused here
 * too; type and subtype are kept in lower case, and parameters keep their spelling and order.
 */
record MediaType(String type, String subtype, Map<String, String> parameters) {

    private static final String SEPARATORS = "()<>@,;:\\\"/[]?={} \t";
    static final MediaType JSON = new MediaType("application", "json", Map.of());

    MediaType {
        parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }

    /**
     * Parses one media type, or gives empty for text that is not one. Not one means: no {@code type/subtype}, a
     * character outside the token set, a wildcard type with a concrete subtype, a bad parameter, a quality that is
     * not a number from 0 to 1, or a charset this JVM does not know.
     */
    static Optional<MediaType> parse(String text) {
        String[] typeAndParameters = text.split(";", 2);
        String fullType = typeAndParameters[0].trim();
        // A lone "*" means any type.
        String[] typeAndSubtype = (fullType.equals("*") ? "*/*" : fullType).split("/", 2);
        if (typeAndSubtype.length < 2) {
            return Optional.empty();
        }
        String type = typeAndSubtype[0];
        String subtype = typeAndSubtype[1];
        if (!isToken(type) || !isToken(subtype) || (type.equals("*") && !subtype.equals("*"))) {
            return Optional.empty();
        }
        String parameterText = typeAndParameters.length > 1 ? typeAndParameters[1] : "";
        return parameters(parameterText)
                .map(named -> new MediaType(type.toLowerCase(Locale.ROOT), subtype.toLowerCase(Locale.ROOT), named))
                .filter(MediaType::hasValidQuality)
                .filter(MediaType::hasKnownCharset);
    }

    /** The {@code q} value, 1 when there is none. */
    double quality() {
        return parameter("q").map(value -> Double.parseDouble(unquoted(value))).orElse(1.0);
    }

    Optional<Charset> charset() {
        return parameter("charset").map(name -> Charset.forName(unquoted(name)));
    }

    /** Whether an answer of type {@code application/json} fits this range. */
    boolean includesJson() {
        boolean anyType = type.equals("*") || type.equals("application");
        return anyType && (subtype.equals("*") || subtype.equals("json") || subtype.equals("*+json"));
    }

    /** {@code application/json} itself, with or without parameters. */
    boolean isJson() {
        return type.equals("application") && subtype.equals("json");
    }

    /** A concrete JSON-based type such as {@code application/problem+json}. */
    boolean isJsonSuffixed() {
        return type.equals("application") && subtype.endsWith("+json") && !subtype.startsWith("*");
    }

    /** Whether this range asks for an HTML page, explicitly or as {@code text/*}. */
    boolean asksForHtml() {
        return type.equals("text") && (subtype.equals("html") || subtype.equals("*"));
    }

    /** This type with this range's quality, as a type the Shelf can answer in. */
    MediaType withQualityOf(MediaType range) {
        Map<String, String> named = new LinkedHashMap<>(parameters);
        range.parameter("q").ifPresent(quality -> named.put("q", quality));
        return new MediaType(type, subtype, named);
    }

    /** The header value without the quality, as a Content-Type: {@code application/json;charset=UTF-8}. */
    String headerValue() {
        String named = parameters.entrySet().stream()
                .filter(parameter -> !parameter.getKey().equalsIgnoreCase("q"))
                .map(parameter -> ";" + parameter.getKey() + "=" + parameter.getValue())
                .collect(Collectors.joining());
        return type + "/" + subtype + named;
    }

    private Optional<String> parameter(String name) {
        return parameters.entrySet().stream()
                .filter(parameter -> parameter.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue)
                .findFirst();
    }

    private boolean hasValidQuality() {
        try {
            double quality = quality();
            return quality >= 0 && quality <= 1;
        } catch (NumberFormatException _) {
            return false;
        }
    }

    private boolean hasKnownCharset() {
        try {
            return parameter("charset").map(name -> Charset.isSupported(unquoted(name))).orElse(true);
        } catch (IllegalCharsetNameException _) {
            return false;
        }
    }

    // name=value pairs split on ";"; a part without "=" is ignored, a bad name or value fails the type.
    private static Optional<Map<String, String>> parameters(String text) {
        Map<String, String> parameters = new LinkedHashMap<>();
        for (String part : splitOutsideQuotes(text)) {
            String parameter = part.trim();
            int equals = parameter.indexOf('=');
            if (parameter.isEmpty() || equals < 0) {
                continue;
            }
            String name = parameter.substring(0, equals).trim();
            String value = parameter.substring(equals + 1).trim();
            if (!isToken(name) || !(isQuoted(value) || isToken(value))) {
                return Optional.empty();
            }
            parameters.put(name, value);
        }
        return Optional.of(parameters);
    }

    private static List<String> splitOutsideQuotes(String text) {
        List<String> parts = new ArrayList<>();
        boolean quoted = false;
        int start = 0;
        for (int position = 0; position < text.length(); position++) {
            char character = text.charAt(position);
            if (character == '"') {
                quoted = !quoted;
            } else if (character == ';' && !quoted) {
                parts.add(text.substring(start, position));
                start = position + 1;
            }
        }
        parts.add(text.substring(start));
        return parts;
    }

    private static boolean isToken(String text) {
        return !text.isEmpty() && text.chars()
                .allMatch(character -> character > 31 && character < 127 && SEPARATORS.indexOf(character) < 0);
    }

    private static boolean isQuoted(String value) {
        return value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"");
    }

    private static String unquoted(String value) {
        return isQuoted(value) ? value.substring(1, value.length() - 1) : value;
    }
}
