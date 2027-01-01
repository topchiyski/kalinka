package academy.junit.spi;

import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The Kalinka server address from the system property {@value #PROPERTY}, for engine use only. Only loopback hosts
 * are accepted, so learner data and tokens stay on this machine, and it is the one class in academy-junit that
 * reads a system property (TEST-CONDITION-ARCHITECTURE-12).
 *
 * @param base scheme, host and port, for example {@code http://localhost:8080}
 */
public record ServerUrl(String base) {

    public static final String PROPERTY = "academy.server.url";
    public static final String DEFAULT = "http://localhost:8080";
    // IPv4 loopback only: the server binds 127.0.0.1 and its Host check accepts only these two.
    private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1");

    /** The raw value of {@value #PROPERTY}, when someone set it. */
    public static Optional<String> explicit() {
        return Optional.ofNullable(System.getProperty(PROPERTY));
    }

    /** Parses and checks a URL; throws IllegalArgumentException with a learner-facing message. */
    public static ServerUrl parse(String value) {
        if (value == null || value.isBlank()) {
            throw invalid(value, "it is empty");
        }
        URI uri;
        try {
            uri = URI.create(value.trim());
        } catch (IllegalArgumentException _) {
            throw invalid(value, "it is not a URL");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw invalid(value, "it must start with http:// or https://");
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!LOOPBACK_HOSTS.contains(host)) {
            throw invalid(value, "the host must be localhost or 127.0.0.1, so learner data and tokens"
                    + " stay on this machine");
        }
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !(path.isEmpty() || path.equals("/"))) {
            throw invalid(value, "it must be only scheme, host and port, for example " + DEFAULT);
        }
        String base = scheme + "://" + host + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
        return new ServerUrl(base);
    }

    /** The {@code Origin} header value for requests to this server: scheme, host and port. */
    public String origin() {
        return base;
    }

    private static IllegalArgumentException invalid(String value, String reason) {
        return new IllegalArgumentException("Kalinka: the system property " + PROPERTY + " is \"" + value
                + "\", but " + reason + ".");
    }
}
