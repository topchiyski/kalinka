package academy.shelf;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The Shelf's paths and the methods each one takes. A path matches segment by segment, exactly
 * and with case; {@code {id}} matches one segment that is not empty.
 */
enum Endpoint {

    BOOKS(List.of("GET", "POST"), "books"),
    BOOK(List.of("GET", "PUT", "PATCH", "DELETE"), "books", "{id}"),
    RESET(List.of("POST"), "reset"),
    TOKEN(List.of("POST"), "auth", "token"),
    BUGS(List.of("GET"), "bugs"),
    ORDERS(List.of("GET", "POST"), "orders"),
    ORDER(List.of("GET"), "orders", "{id}");

    private static final String ID = "{id}";
    // Every method, in the order an Allow value names them.
    private static final List<String> ALLOW_ORDER =
            List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");

    /** An endpoint and, for an endpoint with an id, the id from the path. */
    record Match(Endpoint endpoint, Optional<String> id) {
    }

    private final List<String> methods;
    private final List<String> path;

    Endpoint(List<String> methods, String... underShelf) {
        this.methods = methods;
        this.path = Stream.concat(Stream.of("", "shelf"), Arrays.stream(underShelf))
                .toList();
    }

    /** The endpoint whose path these decoded segments are, if one is. */
    static Optional<Match> find(List<String> segments) {
        return Arrays.stream(values())
                .filter(endpoint -> endpoint.matches(segments))
                .findFirst()
                .map(endpoint -> new Match(endpoint, endpoint.id(segments)));
    }

    /** Whether this path takes the method; a path that takes GET takes HEAD too. */
    boolean answers(String requestMethod) {
        return methods.contains(requestMethod) || (requestMethod.equals("HEAD") && methods.contains("GET"));
    }

    /** The {@code Allow} value of a {@code 405} and of an {@code OPTIONS} answer: every method it takes. */
    String allow() {
        return ALLOW_ORDER.stream()
                .filter(method -> answers(method) || method.equals("OPTIONS"))
                .collect(Collectors.joining(","));
    }

    private boolean matches(List<String> segments) {
        if (segments.size() != path.size()) {
            return false;
        }
        for (int index = 0; index < path.size(); index++) {
            boolean variable = path.get(index).equals(ID);
            if (variable ? segments.get(index).isEmpty() : !path.get(index).equals(segments.get(index))) {
                return false;
            }
        }
        return true;
    }

    private Optional<String> id(List<String> segments) {
        return path.contains(ID) ? Optional.of(segments.get(path.indexOf(ID))) : Optional.empty();
    }
}
