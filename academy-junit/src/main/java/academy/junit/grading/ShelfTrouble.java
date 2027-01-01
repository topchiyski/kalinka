package academy.junit.grading;

import academy.core.AcademyException;

/**
 * Kalinka could not grade because of its own setup, not the learner's test.
 * That means no server, an answer that is not Kalinka's, an item without planted bugs, or a failed reset or listing;
 * it is never a verdict, and no result is recorded for it.
 */
final class ShelfTrouble extends AcademyException {

    ShelfTrouble(String message) {
        super(message);
    }

    ShelfTrouble(String message, Throwable cause) {
        super(message, cause);
    }
}
