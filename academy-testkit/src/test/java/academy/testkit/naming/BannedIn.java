package academy.testkit.naming;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Where the word list bans an old term: in prose only, or everywhere (prose, names, identifiers,
 * keys and file names).
 */
enum BannedIn {
    EVERYWHERE,
    PROSE;

    /** The scope a word list cell names, as written there ("everywhere" or "prose"). */
    static Optional<BannedIn> named(String cell) {
        return Arrays.stream(values())
                .filter(scope -> scope.name().toLowerCase(Locale.ROOT).equals(cell))
                .findFirst();
    }
}
