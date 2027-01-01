package academy.shelf.guard;

import java.util.List;
import java.util.Locale;

/**
 * The localhost guard's decision (FUNCTIONAL-REQUIREMENT-23, DESIGN-CHANGE-01, SECURITY-02 to SECURITY-05), as a pure
 * function. {@code port} is the port the request arrived on.
 *
 * <ol>
 *   <li>{@code Host} must be exactly {@code localhost:<port>} or {@code 127.0.0.1:<port>}
 *       (whole value, ignoring case), on every path. A missing Host is refused.</li>
 *   <li>A request with an {@code Origin} other than {@code http://localhost:<port>} or
 *       {@code http://127.0.0.1:<port>} is refused, any method, any path, preflights included.
 *       More than one Origin is refused.</li>
 *   <li>Any method other than GET, HEAD and OPTIONS also needs that matching Origin and a
 *       non-blank {@code X-Academy-Client}, on every path except {@code /shelf/**}.</li>
 *   <li>{@code /shelf/**} (the Shelf the lessons test) needs only rules 1 and 2, no
 *       {@code X-Academy-Client}: REST Assured sends no Origin, a browser always sends Origin on
 *       a cross-site POST, so rule 2 still stops hostile pages, and the Shelf's data is
 *       throwaway test data reset before every graded run.</li>
 * </ol>
 */
public final class GuardRules {

    private static final String SHELF = "/shelf";
    private static final List<String> SAFE_METHODS = List.of("GET", "HEAD", "OPTIONS");

    private GuardRules() {
    }

    /**
     * Whether the localhost guard lets a request pass.
     *
     * @param method  the request's method, in any case
     * @param path    decoded, normalized path inside the application, for example {@code /api/progress}
     * @param host    the Host header, or null
     * @param origins every Origin header value (empty when there is none)
     * @param client  the X-Academy-Client header, or null
     * @param port    the local port the request arrived on
     * @return true when the request may pass
     */
    public static boolean allows(String method, String path, String host, List<String> origins, String client,
                                 int port) {
        if (!isLocalHost(host, port)) {
            return false;
        }
        if (origins.size() > 1) {
            return false;
        }
        String origin = origins.isEmpty() ? null : origins.getFirst();
        if (origin != null && !isLocalOrigin(origin, port)) {
            return false;
        }
        if (isSafe(method) || isShelf(path)) {
            return true;
        }
        return origin != null && client != null && !client.isBlank();
    }

    private static boolean isLocalHost(String host, int port) {
        return host != null
                && (host.equalsIgnoreCase("localhost:" + port) || host.equalsIgnoreCase("127.0.0.1:" + port));
    }

    private static boolean isLocalOrigin(String origin, int port) {
        return origin.equalsIgnoreCase("http://localhost:" + port)
                || origin.equalsIgnoreCase("http://127.0.0.1:" + port);
    }

    static boolean isSafe(String method) {
        return method != null // GuardRulesTest pins a null method as not safe
                && SAFE_METHODS.contains(method.toUpperCase(Locale.ROOT));
    }

    /** Whether a decoded, normalized path is the Shelf's: {@code /shelf} or below it. */
    public static boolean isShelf(String path) {
        return path != null // GuardRulesTest pins a null path as not the Shelf's
                && (path.equals(SHELF) || path.startsWith(SHELF + "/"));
    }
}
