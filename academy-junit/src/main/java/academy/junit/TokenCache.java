package academy.junit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Keeps the admin bearer token of each server base URI for the systemUnderTest spec (FUNCTIONAL-REQUIREMENT-11).
 * A token is kept from its first use until 30 seconds before it expires, and one cache serves the whole JVM
 * ({@link #shared()}).
 */
final class TokenCache {

    private static final Duration REFRESH_MARGIN = Duration.ofSeconds(30);

    /** A fresh token and its lifetime in seconds. */
    record Token(String value, long expiresInSeconds) {
    }

    private record Entry(String token, Instant refreshAt) {
    }

    private static final TokenCache SHARED = new TokenCache(Clock.systemUTC(), new HttpFetcher());

    private final Clock clock;
    private final HttpFetcher fetcher;
    private final Map<String, Entry> tokens = new HashMap<>();

    TokenCache(Clock clock, HttpFetcher fetcher) { // AcademyExtensionTest pins this constructor
        this.clock = Objects.requireNonNull(clock, "clock");
        this.fetcher = Objects.requireNonNull(fetcher, "fetcher");
    }

    static TokenCache shared() {
        return SHARED;
    }

    /** The admin token for {@code baseUri}, fetched now if there is none or it is about to expire. */
    synchronized String token(String baseUri) {
        Instant now = clock.instant();
        Entry entry = tokens.get(baseUri);
        if (entry == null || !now.isBefore(entry.refreshAt())) {
            Token fresh = fetcher.fetch(baseUri);
            entry = new Entry(fresh.value(), now.plusSeconds(fresh.expiresInSeconds()).minus(REFRESH_MARGIN));
            tokens.put(baseUri, entry);
        }
        return entry.token();
    }
}
