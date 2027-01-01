package academy.shelf.guard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The guard's decision table, one rule at a time (unit level; the HTTP level is LocalhostGuardTest). */
class GuardRulesTest {

    private static final int PORT = 8080;
    private static final List<String> NO_ORIGIN = List.of();
    private static final List<String> LOCAL = List.of("http://localhost:8080");

    private static boolean allows(String method, String path, String host, List<String> origins, String client) {
        return GuardRules.allows(method, path, host, origins, client, PORT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"localhost:8080", "127.0.0.1:8080", "LOCALHOST:8080"})
    void acceptsTheTwoLoopbackHostsWithThePort(String host) {
        assertThat(allows("GET", "/api/progress", host, NO_ORIGIN, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"evil.example:8080", "127.0.0.1.evil.example", "127.0.0.1.evil.example:8080",
            "localhost.evil.example:8080", "evil-localhost:8080", "localhost:8080.evil.example", "localhost:80800",
            "localhost:808", "localhost", "127.0.0.1", "localhost:8081", "[::1]:8080", "127.0.0.2:8080",
            " localhost:8080", "localhost:8080 ", "", "0.0.0.0:8080"})
    void refusesEveryOtherHost(String host) {
        assertThat(allows("GET", "/api/progress", host, NO_ORIGIN, null)).isFalse();
        assertThat(allows("GET", "/shelf/books/1", host, NO_ORIGIN, null)).isFalse();
        assertThat(allows("GET", "/index.html", host, NO_ORIGIN, null)).isFalse();
    }

    @Test
    void refusesAMissingHost() {
        assertThat(allows("GET", "/", null, NO_ORIGIN, null)).isFalse();
    }

    @Test
    void usesTheRequestPort() {
        assertThat(GuardRules.allows("GET", "/", "localhost:9000", NO_ORIGIN, null, 9000)).isTrue();
        assertThat(GuardRules.allows("GET", "/", "localhost:8080", NO_ORIGIN, null, 9000)).isFalse();
        assertThat(GuardRules.allows("POST", "/api/x", "127.0.0.1:9000", List.of("http://127.0.0.1:9000"), "c", 9000))
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://evil.example", "http://localhost:8080.evil.example", "http://localhost:8081",
            "https://localhost:8080", "http://localhost", "null", "http://127.0.0.1.evil.example:8080", "",
            "http://localhost:8080/"})
    void refusesAForeignOriginOnAnyMethodAndPath(String origin) {
        for (String method : List.of("GET", "HEAD", "OPTIONS", "POST", "PUT", "PATCH", "DELETE")) {
            for (String path : List.of("/api/progress", "/shelf/books/1", "/shelf/auth/token", "/index.html",
                    "/actuator/health")) {
                assertThat(allows(method, path, "localhost:8080", List.of(origin), "academy-junit"))
                        .as("%s %s Origin %s", method, path, origin).isFalse();
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8080", "http://127.0.0.1:8080", "HTTP://LOCALHOST:8080"})
    void acceptsTheLocalOrigins(String origin) {
        assertThat(allows("GET", "/api/progress", "localhost:8080", List.of(origin), null)).isTrue();
        assertThat(allows("POST", "/api/events/notify", "localhost:8080", List.of(origin), "academy-junit")).isTrue();
    }

    @Test
    void refusesTwoOrigins() {
        assertThat(allows("GET", "/", "localhost:8080", List.of("http://localhost:8080", "http://localhost:8080"), "c"))
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE", "post", "TRACE", "PROPFIND"})
    void stateChangingRequestsOutsideShelfNeedOriginAndClientHeader(String method) {
        for (String path : List.of("/api/events/notify", "/api/progress/reset", "/actuator/health", "/index.html",
                "/", "/shelfx", "/api/shelf/x")) {
            assertThat(allows(method, path, "localhost:8080", NO_ORIGIN, "academy-junit")).as("no Origin").isFalse();
            assertThat(allows(method, path, "localhost:8080", LOCAL, null)).as("no client header").isFalse();
            assertThat(allows(method, path, "localhost:8080", LOCAL, "")).as("empty client header").isFalse();
            assertThat(allows(method, path, "localhost:8080", LOCAL, "   ")).as("blank client header").isFalse();
            assertThat(allows(method, path, "localhost:8080", LOCAL, "academy-junit")).as("both").isTrue();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "HEAD", "OPTIONS", "get"})
    void safeMethodsNeedNoOriginOrClientHeader(String method) {
        assertThat(allows(method, "/api/progress", "localhost:8080", NO_ORIGIN, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/shelf", "/shelf/", "/shelf/books", "/shelf/auth/token", "/shelf/reset"})
    void shelfNeedsOnlyTheHostAndOriginChecks(String path) {
        for (String method : List.of("POST", "PUT", "PATCH", "DELETE")) {
            assertThat(allows(method, path, "localhost:8080", NO_ORIGIN, null)).as("REST Assured: no Origin").isTrue();
            assertThat(allows(method, path, "localhost:8080", LOCAL, null)).as("local Origin").isTrue();
            assertThat(allows(method, path, "evil.example:8080", NO_ORIGIN, null)).as("foreign Host").isFalse();
            assertThat(allows(method, path, "localhost:8080", List.of("http://evil.example"), null))
                    .as("foreign Origin").isFalse();
        }
    }

    @Test
    void nullMethodOrPathIsNotSafeAndNotShelf() {
        assertThat(GuardRules.isSafe(null)).isFalse();
        assertThat(GuardRules.isShelf(null)).isFalse();
        assertThat(allows(null, "/api/x", "localhost:8080", NO_ORIGIN, null)).isFalse();
        assertThat(allows("POST", null, "localhost:8080", NO_ORIGIN, null)).isFalse();
    }
}
