package academy.server.diagnose;

import java.util.List;
import java.util.Optional;

/** The two bundles: the setup bundle by default, the grade dispute bundle with {@code --grade}. */
enum BundleKind {

    SETUP("setup", "setup"),
    GRADE("grade", "grade dispute");

    /** The one argument the command takes. */
    static final String GRADE_FLAG = "--grade";

    private final String word;
    private final String description;

    BundleKind(String word, String description) {
        this.word = word;
        this.description = description;
    }

    /** The kind the arguments ask for; empty for any other argument or more than one. */
    static Optional<BundleKind> of(List<String> arguments) {
        if (arguments.isEmpty()) {
            return Optional.of(SETUP);
        }
        if (arguments.equals(List.of(GRADE_FLAG))) {
            return Optional.of(GRADE);
        }
        return Optional.empty();
    }

    /** The word in the bundle's name: kalinka-setup-... or kalinka-grade-.... */
    String word() {
        return word;
    }

    /** What the bundle is called in the lines the person reads. */
    String description() {
        return description;
    }
}
