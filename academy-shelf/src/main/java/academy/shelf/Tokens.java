package academy.shelf;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bearer tokens of the Shelf (Shelf API, Authentication). A token names the user it was issued to and is valid for
 * {@link #EXPIRES_IN} after that. A reset does not revoke tokens: academy-junit keeps one admin token per JVM while
 * the engine resets the Shelf before every run.
 */
final class Tokens {

    static final Duration EXPIRES_IN = Duration.ofSeconds(3600);

    private record Issued(User user, Instant at) {
    }

    private final Clock clock;
    private final Map<String, Issued> issued = new ConcurrentHashMap<>();

    Tokens() {
        this(Clock.systemUTC());
    }

    Tokens(Clock clock) {
        this.clock = clock;
    }

    /** The user with these credentials, if they match one exactly. */
    static Optional<User> signIn(String username, String password) {
        return SeedData.USERS.stream()
                .filter(user -> user.username().equals(username) && user.password().equals(password))
                .findFirst();
    }

    /** A new random token for {@code user}. */
    String issue(User user) {
        String token = UUID.randomUUID().toString();
        issued.put(token, new Issued(user, clock.instant()));
        return token;
    }

    /** The user of a token this service issued less than {@link #EXPIRES_IN} ago. */
    Optional<User> userOf(String token) {
        if (token == null) { // a request without a token is anonymous; TokensTest pins userOf(null) as empty
            return Optional.empty();
        }
        Issued entry = issued.get(token);
        if (entry == null || !clock.instant().isBefore(entry.at().plus(EXPIRES_IN))) {
            return Optional.empty();
        }
        return Optional.of(entry.user());
    }
}
