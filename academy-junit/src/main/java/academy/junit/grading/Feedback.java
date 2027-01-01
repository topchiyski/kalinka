package academy.junit.grading;

import academy.junit.grading.GradingRules.Grade;
import academy.junit.grading.GradingRules.Row;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Every sentence the grading engine shows a learner, in one place.
 * It says what was caught and what escaped and praises the catch, never the person; a hidden bug shows its ID
 * only.
 */
final class Feedback {

    private static final String START_KALINKA =
            "Start it with ./academy (on Windows: academy.cmd) and run the test again.";
    private static final int MESSAGE_LIMIT = 300;
    private static final Pattern ITEM_KEY = Pattern.compile("[^/]+/([0-9]{2})-[^/]+/([a-z]+(?:-[a-z]+)*)-([0-9]+)");

    private Feedback() {
    }

    /**
     * The block printed after a graded run: the bug-free Shelf, one line per bug, each followed by
     * a line per crashed row that line does not show, the count. An item whose bugs are all hidden
     * prints the count only.
     */
    static String report(String item, List<Grade> grades) {
        if (allHidden(grades)) {
            return count(item, grades);
        }
        return Stream.of(Stream.of(row("bug-free Shelf", "PASS", "")),
                        grades.stream().flatMap(Feedback::lineWithCrashedRows),
                        Stream.of(count(item, grades)))
                .flatMap(lines -> lines)
                .collect(Collectors.joining(System.lineSeparator()));
    }

    /**
     * The failure message of a test that did not catch every bug: the count, then those bugs. An
     * item whose bugs are all hidden shows the count only (FUNCTIONAL-REQUIREMENT-44).
     */
    static String notCaught(String item, List<Grade> grades) {
        if (allHidden(grades)) {
            return count(item, grades);
        }
        return Stream.concat(Stream.of(count(item, grades)),
                        grades.stream().filter(grade -> !grade.caught()).map(Feedback::line))
                .collect(Collectors.joining(System.lineSeparator()));
    }

    /**
     * FUNCTIONAL-REQUIREMENT-16: the grading of a {@code @BadExample} test, under the label that says its escapes are
     * on purpose.
     */
    static String badExample(String grading) {
        return "this is the bad example. It lets some bugs through on purpose; the good example catches them."
                + System.lineSeparator() + grading;
    }

    /** GRADER-RULE-1, printed when the learner's test failed against the bug-free Shelf. */
    static String notGraded(String item) {
        return label(item) + ": not graded. Make your test pass against the bug-free Shelf first;"
                + " its failure is shown with this test.";
    }

    static String unreachable(String base) {
        return "Kalinka could not reach its server at " + base + ", so this test cannot be graded. " + START_KALINKA;
    }

    static String listingRefused(String base, int status) {
        return notKalinka(base, "GET " + HttpTarget.BUGS_PATH + " answered " + status);
    }

    static String listingNotJson(String base) {
        return notKalinka(base, "the bug listing is not JSON");
    }

    static String listingNotAnArray(String base) {
        return notKalinka(base, "the bug listing is not a JSON array");
    }

    static String listedBugIncomplete(String base) {
        return notKalinka(base, "a bug in the listing has no id or hidden");
    }

    private static String notKalinka(String base, String found) {
        return "Something answered at " + base + ", but it is not the Kalinka server (" + found + ")."
                + " Stop that program, or point academy.server.url at Kalinka. " + START_KALINKA;
    }

    static String noBugs(String item) {
        return "The Kalinka server has no planted bugs for " + item + ", so this test cannot be graded."
                + " Check the item ID in @Lesson or in @GradedAgainstBugs(of = ...). If it is right, this"
                + " Kalinka is older than the lesson: update it and start it again with ./academy.";
    }

    static String resetFailed(String base, int status) {
        return "The Kalinka server at " + base + " could not reset its data (it answered " + status + ")."
                + " Restart it with ./academy and run the test again.";
    }

    static String withoutLesson() {
        return "@GradedAgainstBugs needs @Lesson on the same method, for example"
                + " @Lesson(\"rest-assured/01-first-request/exercise-1\").";
    }

    /** TEST-CONDITION-GRADER-13: the lesson contract grades an exercise as one plain test. */
    static String repeated() {
        return "@GradedAgainstBugs does not work with @RepeatedTest. The lesson contract grades an exercise"
                + " as one plain @Test, run once against each planted bug. Use @Test.";
    }

    static String templateNotSupportedYet() {
        return notSupportedYet("another test template");
    }

    static String factoryNotSupportedYet() {
        return notSupportedYet("@TestFactory");
    }

    private static String notSupportedYet(String annotation) {
        return "@GradedAgainstBugs with " + annotation + " is not supported yet. Use @Test or @ParameterizedTest.";
    }

    private static boolean allHidden(List<Grade> grades) {
        return grades.stream().allMatch(grade -> grade.bug().hidden());
    }

    private static Stream<String> lineWithCrashedRows(Grade grade) {
        // GRADER-RULE-3: a crashed row stays in sight even when another row caught the bug.
        return Stream.concat(Stream.of(line(grade)), grade.crashedRows().stream().map(Feedback::rowLine));
    }

    private static String line(Grade grade) {
        return row(grade.bug().id(), grade.verdict().name(), note(grade));
    }

    private static String rowLine(Row crashed) {
        Grade grade = crashed.grade();
        return row(grade.bug().id() + " row " + crashed.number(), grade.verdict().name(), note(grade));
    }

    private static String note(Grade grade) {
        String hidden = grade.bug().hidden() ? "(hidden)" : "";
        if (grade.errored()) {
            String crash = "Your test crashed instead of failing an assertion, so this does not count: "
                    + grade.failure().map(Feedback::summary).orElse("it did not run");
            return hidden.isEmpty() ? crash : hidden + " " + crash;
        }
        return grade.visibleHint().map(hint -> "Hint: " + hint)
                .or(() -> grade.visibleMessage().map(Feedback::oneLine))
                .orElse(hidden);
    }

    private static String count(String item, List<Grade> grades) {
        long caught = grades.stream().filter(Grade::caught).count();
        return label(item) + ": " + caught + " of " + grades.size() + (grades.size() == 1 ? " bug" : " bugs")
                + " caught";
    }

    // The learner reads "Lesson 01, exercise 1", not the item's key. A key of another form is shown as it is.
    private static String label(String item) {
        Matcher key = ITEM_KEY.matcher(item);
        if (!key.matches()) {
            return item;
        }
        return "Lesson " + key.group(1) + ", " + key.group(2).replace('-', ' ') + " " + key.group(3);
    }

    private static String row(String run, String outcome, String note) {
        return String.format("  %-46s %-8s %s", run, outcome, note).stripTrailing();
    }

    private static String summary(Throwable failure) {
        String message = oneLine(Optional.ofNullable(failure.getMessage()).orElse(""));
        return failure.getClass().getSimpleName() + (message.isEmpty() ? "" : ": " + message);
    }

    private static String oneLine(String message) {
        String line = message.strip().replaceAll("\\s*\\R\\s*", " ");
        return line.length() > MESSAGE_LIMIT ? line.substring(0, MESSAGE_LIMIT) + "..." : line;
    }
}
