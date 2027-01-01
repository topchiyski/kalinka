package academy.junit.grading;

/**
 * Fails a graded test that passed on the bug-free Shelf but did not catch every planted bug.
 * The message is the whole story, so it carries no stack trace.
 */
final class BugsNotCaught extends AssertionError {

    BugsNotCaught(String message) {
        super(message);
        setStackTrace(new StackTraceElement[0]);
    }
}
