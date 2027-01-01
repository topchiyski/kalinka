package academy.junit.spi;

import java.util.Optional;

/**
 * The planted bug that requests from this JVM select.
 * The grading engine sets it around each bug run and the systemUnderTest specs read it on every request, while lesson
 * code never touches it; it holds one value for the whole JVM, not one per thread, because JUnit runs a timed test on
 * another thread and a request without the selector would be graded against the bug-free Shelf.
 */
public final class CurrentBug {

    /** The request header that selects a planted bug in the Shelf (technical design 6.4). */
    public static final String HEADER = "X-Academy-Bug";

    private static volatile String selected;

    private CurrentBug() {
    }

    /** Selects a planted bug for every request this JVM sends. Engine use only. */
    public static void set(String bugId) {
        if (bugId == null || bugId.isBlank()) {
            throw new IllegalArgumentException("bugId must not be blank; use clear() for the bug-free Shelf");
        }
        selected = bugId;
    }

    /** Back to the bug-free Shelf. Engine use only. */
    public static void clear() {
        selected = null;
    }

    /**
     * The selected planted bug; empty for the bug-free Shelf, whose requests carry no selector
     * (TEST-CONDITION-GRADER-08).
     */
    public static Optional<String> get() {
        return Optional.ofNullable(selected);
    }
}
