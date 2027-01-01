package academy.testkit.naming;

/** Where an old form is looked for. */
enum OldFormScope {
    /** A whole word anywhere: in names, code, prose and every other text. */
    WORD,
    /** A whole word of a file or folder name or a Java identifier only, because in prose it is often English. */
    NAME_WORD,
    /** A pattern found anywhere in a line of any file. */
    TEXT
}
