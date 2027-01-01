package academy.core;

/**
 * Kalinka's own trouble, as opposed to a bug in the learner's test: the base of every exception Kalinka throws on
 * purpose. Its message says what was expected, what was found and what to do next, in plain words, because a
 * learner reads it; it never names the user's home or a secret.
 */
public abstract class AcademyException extends RuntimeException {

    /** An exception with its message; a blank message is refused. */
    protected AcademyException(String message) {
        super(required(message));
    }

    /** An exception with its message and the failure that caused it; a blank message is refused. */
    protected AcademyException(String message, Throwable cause) {
        super(required(message), cause);
    }

    private static String required(String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("an exception of Kalinka needs a message that says what to do next");
        }
        return message;
    }
}
