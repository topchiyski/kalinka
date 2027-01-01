package academy.junit;

import java.util.regex.Pattern;

/** The item ID format of {@link Lesson}: {@code <course>/<lesson number>-<lesson>/<kind>-<n>}. */
final class LessonId {

    private static final String EXPECTED = "<course>/<lesson number>-<lesson>/<kind>-<n>, for example"
            + " rest-assured/03-collections-and-pagination/exercise-2, with kind one of theory, example,"
            + " bad-and-good-example, common-mistake, exercise, solution, takeaway, real-incident, prediction,"
            + " red-test";

    private static final Pattern FORMAT = Pattern.compile("[a-z][a-z0-9-]*/[0-9]{2}-[a-z0-9-]+/"
            + "(theory|example|bad-and-good-example|common-mistake|exercise|solution|takeaway|real-incident|prediction"
            + "|red-test)-[1-9][0-9]*");

    private LessonId() {
    }

    static boolean isValid(String id) {
        return FORMAT.matcher(id).matches();
    }

    /** The message for a malformed ID; names the ID and the expected format. */
    static String problem(String id) {
        return "@Lesson(\"" + id + "\") is not a valid item ID. Expected " + EXPECTED + ".";
    }
}
