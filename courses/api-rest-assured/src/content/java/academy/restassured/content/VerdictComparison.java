package academy.restassured.content;

import academy.core.event.Verdict;
import academy.restassured.content.GradedRunner.BugVerdict;
import org.junit.platform.engine.TestExecutionResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compares what the IDE showed for one run of a lesson test with the row the results page shows
 * after it, field by field: the status, the planted bugs with their verdicts and hints, the
 * hidden bugs and the count of bugs caught. It reads both sides and never grades.
 */
final class VerdictComparison {

    /** The count line the grading engine prints after a graded run. */
    private static final Pattern COUNT =
            Pattern.compile("(?m)^Lesson \\d{2}, [a-z ]+ \\d+: \\d+ of \\d+ bugs? caught$");
    private static final Pattern ITEM_KEY = Pattern.compile("[^/]+/([0-9]{2})-[^/]+/([a-z]+(?:-[a-z]+)*)-([0-9]+)");

    private VerdictComparison() {
    }

    /** Each field where the page differs from the IDE, naming the item, the run and both values. */
    static List<String> differences(String item, IdeRun ide, PageRow page) {
        String where = item + ", run " + ide.test() + ": ";
        List<String> differences = new ArrayList<>();
        statusDifference(ide, page).ifPresent(difference -> differences.add(where + difference));
        bugDifferences(ide.verdicts(), page.bugs()).forEach(difference -> differences.add(where + difference));
        countDifference(ide, page).ifPresent(difference -> differences.add(where + difference));
        return List.copyOf(differences);
    }

    /** The one mapping table: the word the page writes for each result the IDE shows. */
    static String pageWordFor(TestExecutionResult.Status ide) {
        return switch (ide) {
            case SUCCESSFUL -> "PASSED";
            case FAILED -> "FAILED";
            case ABORTED -> "ABORTED";
        };
    }

    private static Optional<String> statusDifference(IdeRun ide, PageRow page) {
        String expected = pageWordFor(ide.status());
        if (expected.equals(page.lastStatus())) {
            return Optional.empty();
        }
        return Optional.of("the status differs. The IDE shows " + ide.status() + ", which the page writes as "
                + expected + ". The page shows " + page.lastStatus() + ".");
    }

    private static List<String> bugDifferences(List<BugVerdict> ide, List<BugVerdict> page) {
        List<String> ideBugs = ide.stream().map(BugVerdict::bug).toList();
        List<String> pageBugs = page.stream().map(BugVerdict::bug).toList();
        if (!ideBugs.equals(pageBugs)) {
            return List.of("the planted bugs differ. The IDE shows " + String.join(", ", ideBugs)
                    + ". The page shows " + String.join(", ", pageBugs) + ".");
        }
        List<String> differences = new ArrayList<>();
        for (int index = 0; index < ide.size(); index++) {
            differences.addAll(differencesOf(ide.get(index), page.get(index)));
        }
        return differences;
    }

    private static List<String> differencesOf(BugVerdict ide, BugVerdict page) {
        String bug = ide.bug();
        List<String> differences = new ArrayList<>();
        if (ide.verdict() != page.verdict()) {
            differences.add("the verdict of " + bug + " differs. The IDE shows " + ide.verdict()
                    + ". The page shows " + page.verdict() + ".");
        }
        if (ide.hidden() != page.hidden()) {
            differences.add("whether " + bug + " is hidden differs. The IDE shows " + hiddenText(ide)
                    + ". The page shows " + hiddenText(page) + ".");
        }
        boolean hidden = ide.hidden() || page.hidden();
        boolean hinted = ide.hint().isPresent() || page.hint().isPresent();
        if (hidden && hinted) {
            // GRADER-RULE-5: a hidden bug never shows its hint, on either side.
            differences.add(bug + " is hidden, so it shows no hint. The IDE shows " + hintText(ide.hint())
                    + ". The page shows " + hintText(page.hint()) + ".");
        } else if (!ide.hint().equals(page.hint())) {
            differences.add("the hint of " + bug + " differs. The IDE shows " + hintText(ide.hint())
                    + ". The page shows " + hintText(page.hint()) + ".");
        }
        return differences;
    }

    private static Optional<String> countDifference(IdeRun ide, PageRow page) {
        String pageCount = countOf(page);
        Matcher printed = COUNT.matcher(ide.printed());
        if (!printed.find()) {
            return Optional.of("the count of bugs caught differs. The IDE printed no count. The page shows "
                    + pageCount + ".");
        }
        if (printed.group().equals(pageCount)) {
            return Optional.empty();
        }
        return Optional.of("the count of bugs caught differs. The IDE shows " + printed.group()
                + ". The page shows " + pageCount + ".");
    }

    private static String countOf(PageRow page) {
        // In the words the grading engine prints after a graded run (Feedback.java).
        long caught = page.bugs().stream().filter(bug -> bug.verdict() == Verdict.CAUGHT).count();
        int bugs = page.bugs().size();
        return labelOf(page.item()) + ": " + caught + " of " + bugs + (bugs == 1 ? " bug" : " bugs") + " caught";
    }

    // Stated here again on purpose: this check is an oracle for the engine's words, so it does not call the engine.
    private static String labelOf(String item) {
        Matcher key = ITEM_KEY.matcher(item);
        if (!key.matches()) {
            return item;
        }
        return "Lesson " + key.group(1) + ", " + key.group(2).replace('-', ' ') + " " + key.group(3);
    }

    private static String hiddenText(BugVerdict bug) {
        return bug.hidden() ? "hidden" : "not hidden";
    }

    private static String hintText(Optional<String> hint) {
        return hint.map(text -> "the hint \"" + text + "\"").orElse("no hint");
    }
}
