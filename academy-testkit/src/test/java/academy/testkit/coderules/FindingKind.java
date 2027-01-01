package academy.testkit.coderules;

import java.util.Locale;

/** Which Java rule a finding breaks; each kind but the last has a breaking fixture in its own folder. */
enum FindingKind {
    ASSERTION_LIBRARY,
    ONE_LETTER_NAME,
    ANONYMOUS_CLASS,
    INNER_CLASS,
    LOCAL_CLASS,
    HELPER_CLASS,
    NESTED_CLASS_NOT_PRIVATE,
    JAVADOC_MISSING,
    JAVADOC_ON_PRIVATE,
    CONSOLE_PRINT,
    NO_ROW;

    /** The folder under the fixtures folder that holds this kind's breaking fixture, such as one-letter-name. */
    String fixtureFolder() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
