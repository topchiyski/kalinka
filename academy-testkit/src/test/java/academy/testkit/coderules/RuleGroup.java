package academy.testkit.coderules;

/** A group of Java rules; a row of the path table turns groups on for the files it names. */
enum RuleGroup {

    /** Core tests assert with AssertJ, never with JUnit's assertions or Hamcrest. */
    ASSERTJ_ONLY,

    /** Whole-word names; no anonymous, inner or local classes; a class of static members has one shape. */
    READABLE_JAVA,

    /** A static nested class is private to the class it sits in. */
    PRIVATE_NESTED_CLASSES,

    /** Javadoc on every public type and every public method, and none on a private member. */
    JAVADOC,

    /** No print to System.out or System.err and no printStackTrace(), except in a listed console writer. */
    NO_CONSOLE_PRINT
}
