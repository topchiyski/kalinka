package academy.core.redact;

import academy.testkit.TestCase;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TEST-CONDITION-LOG-15: for any message holding the home path, in any supported form, at any position
 * (also across the 500 character limit), the output never contains the home path or the
 * username. The filler text is built from characters a username never has, because version 1
 * redacts the home path, not the username on its own (a recorded limit).
 */
class RedactionProperties {

    /** A user home and the username at its end. */
    record Home(String path, String username, boolean windows) {
    }

    /** One piece of a message: filler, or the home in one of its forms followed by a path tail. */
    record Piece(String filler, int form, boolean flipCase) {
    }

    @Property(tries = 1000)
    @TestCase("TEST-CONDITION-LOG-15")
    void outputNeverContainsTheHomePathOrTheUsername(@ForAll("homes") Home home, @ForAll("pieces") List<Piece> pieces) {
        String message = message(home, pieces);

        String result = new Redactor(home.path()).redact(message);

        String haystack = home.windows() ? result.toLowerCase(Locale.ROOT) : result;
        for (String leak : List.of(home.username(), Redactor.percentEncode(home.username()),
                Redactor.percentEncode(home.username()).toLowerCase(Locale.ROOT), home.path(), home.path().replace('\\', '/'))) {
            String needle = home.windows() ? leak.toLowerCase(Locale.ROOT) : leak;
            assertThat(haystack).as("redacted %s", message).doesNotContain(needle);
        }
        assertThat(result.length()).isLessThanOrEqualTo(Redactor.MAX_LENGTH + Redactor.TRUNCATION_MARKER.length());
    }

    static String message(Home home, List<Piece> pieces) {
        StringBuilder sb = new StringBuilder();
        for (Piece piece : pieces) {
            sb.append(piece.filler());
            if (piece.form() >= 0) {
                String form = switch (piece.form() % 4) {
                    case 0 -> home.path();
                    case 1 -> home.windows() ? home.path().replace('\\', '/') : home.path().replace('/', '\\');
                    case 2 -> Redactor.percentEncode(home.path());
                    default -> Redactor.percentEncode(home.path().replace('\\', '/'));
                };
                if (home.windows() && piece.flipCase()) {
                    form = flip(form);
                }
                // The tail has no letters, so it can never contain a username by accident.
                sb.append(form).append(home.windows() ? "\\1.2" : "/1.2");
            }
        }
        return sb.toString();
    }

    static String flip(String text) {
        StringBuilder out = new StringBuilder();
        text.codePoints().forEach(cp -> out.appendCodePoint(Character.isUpperCase(cp) ? Character.toLowerCase(cp) : Character.toUpperCase(cp)));
        return out.toString();
    }

    @Provide
    Arbitrary<Home> homes() {
        Arbitrary<String> username = Combinators.combine(
                Arbitraries.strings().withCharRange('a', 'z').withCharRange('A', 'Z').withCharRange('А', 'я').ofLength(1),
                Arbitraries.strings().withCharRange('a', 'z').withCharRange('A', 'Z').withCharRange('А', 'я').withChars(' ')
                        .ofMinLength(1).ofMaxLength(12),
                Arbitraries.strings().withCharRange('a', 'z').withCharRange('А', 'я').ofLength(1))
                .as((first, middle, last) -> first + middle + last);
        return Combinators.combine(username, Arbitraries.of(0, 1, 2), Arbitraries.strings().withCharRange('A', 'Z').ofLength(1))
                .as((user, os, drive) -> switch (os) {
                    case 0 -> new Home("/home/" + user, user, false);
                    case 1 -> new Home("/Users/" + user, user, false);
                    default -> new Home(drive + ":\\Users\\" + user, user, true);
                });
    }

    @Provide
    Arbitrary<List<Piece>> pieces() {
        Arbitrary<String> filler = Arbitraries.strings().withChars("0123456789 .,:;()[]{}=+-_#@!/\\~%\t".toCharArray())
                .ofMaxLength(300);
        Arbitrary<Piece> piece = Combinators.combine(filler, Arbitraries.integers().between(-1, 3), Arbitraries.of(true, false))
                .as(Piece::new);
        return piece.list().ofMinSize(1).ofMaxSize(6)
                .filter(list -> list.stream().anyMatch(chosen -> chosen.form() >= 0));
    }
}
