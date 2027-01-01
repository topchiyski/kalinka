package academy.restassured.content;

import academy.core.event.Verdict;
import academy.restassured.content.DocumentedRed.ErrorsUnder;
import academy.restassured.content.DocumentedRed.OnTheCorrectBuild;
import academy.restassured.content.GradedRunner.GradedRun;
import academy.restassured.content.GradedRunner.BugVerdict;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The planted-bug proofs as findings over what the grading engine recorded for one run. An empty
 * list means the run proves what it should. Nothing here grades: the verdicts are the engine's.
 */
final class BugProofs {

    private BugProofs() {
    }

    /** GRADER-RULE-1: a run is graded only when it passed on the bug-free Shelf. */
    static List<String> notGraded(GradedRun run) {
        return run.graded() ? List.of()
                : List.of(run.test() + " was not graded: it fails on the bug-free Shelf, so no bug ran.");
    }

    /** TEST-CONDITION-CONTENT-05: each bug of the item was caught. */
    static List<String> notCaught(GradedRun run, List<String> bugs) {
        List<String> findings = new ArrayList<>();
        for (String bug : bugs) {
            Optional<BugVerdict> verdict = run.verdictOf(bug);
            if (verdict.isEmpty()) {
                findings.add(run.test() + ": " + bug + " did not run.");
            } else if (verdict.get().verdict() != Verdict.CAUGHT) {
                findings.add(run.test() + ": " + bug + " was not caught (" + verdict.get().verdict() + ").");
            }
        }
        return List.copyOf(findings);
    }

    /**
     * TEST-CONDITION-CONTENT-08, GRADER-RULE-2 and GRADER-RULE-3: no bug run ended in an error instead of an
     * assertion failure.
     */
    static List<String> crashed(GradedRun run) {
        return run.verdicts().stream().filter(verdict -> verdict.verdict() == Verdict.ERRORED)
                .map(verdict -> run.test() + ": under " + verdict.bug() + " the test ended in an error, not in an "
                        + "assertion failure, so the bug does not count as caught.")
                .toList();
    }

    /** TEST-CONDITION-CONTENT-06: a bad example lets at least one bug of its pair through. */
    static List<String> missesNothing(GradedRun run) {
        boolean missesOne = run.verdicts().stream().anyMatch(verdict -> verdict.verdict() == Verdict.ESCAPED);
        return !run.graded() || missesOne ? List.of()
                : List.of(run.test() + " is marked as the bad example but catches every bug, so it shows "
                        + "nothing that the good example adds.");
    }

    /** TEST-CONDITION-CONTENT-06: the hint shown for each visible bug that escaped is the catalog's hint for it. */
    static List<String> hintsUnlikeTheCatalog(GradedRun run, BugCatalog catalog) {
        List<String> findings = new ArrayList<>();
        for (BugVerdict verdict : run.verdicts()) {
            if (verdict.verdict() != Verdict.ESCAPED || verdict.hidden()) {
                continue;
            }
            Optional<String> catalogued = catalog.row(verdict.bug()).flatMap(BugCatalog.Row::hint);
            if (!verdict.hint().equals(catalogued)) {
                findings.add(run.test() + ": the hint shown for " + verdict.bug() + " is \"" + verdict.hint().orElse("")
                        + "\", but the catalog gives \"" + catalogued.orElse("") + "\".");
            }
        }
        return List.copyOf(findings);
    }

    /** TEST-CONDITION-CONTENT-09: a solution whose bugs the Shelf serves passes. */
    static List<String> failing(GradedRun run) {
        return run.passed() ? List.of() : List.of(run.test() + " does not pass.");
    }

    /** TEST-CONDITION-CONTENT-09: each solution item of the lessons has a solution test that compiled. */
    static List<String> solutionsMissing(List<String> solutionItems, Set<String> solved) {
        return solutionItems.stream().filter(item -> !solved.contains(item))
                .map(item -> item + " has no solution test in the solution sources.")
                .toList();
    }

    /** TEST-CONDITION-CONTENT-20: a red test as shipped is red in the way its lesson documents. */
    static List<String> notRedAsDocumented(GradedRun run, DocumentedRed documented) {
        return switch (documented) {
            case OnTheCorrectBuild(List<String> fragments) -> notRedOnTheCorrectBuild(run, fragments);
            case ErrorsUnder(List<String> bugs) -> notErroredUnder(run, bugs);
        };
    }

    /** TEST-CONDITION-CONTENT-21: each red-test item of the lessons has exactly one reference repair. */
    static List<String> repairsMissing(List<String> redTestItems, List<String> repaired) {
        Map<String, Long> repairs = repaired.stream()
                .collect(Collectors.groupingBy(item -> item, Collectors.counting()));
        return redTestItems.stream()
                .filter(item -> repairs.getOrDefault(item, 0L) != 1)
                .map(item -> item + " needs exactly one reference repair in the solution sources, found "
                        + repairs.getOrDefault(item, 0L) + ".")
                .toList();
    }

    private static List<String> notRedOnTheCorrectBuild(GradedRun run, List<String> fragments) {
        if (run.graded()) {
            return List.of(run.test() + " passes on the bug-free Shelf, but its lesson says it fails there with "
                    + fragments + ".");
        }
        String failure = run.failure().orElse("no message");
        List<String> missing = fragments.stream().filter(fragment -> !failure.contains(fragment)).toList();
        return missing.isEmpty() ? List.of()
                : List.of(run.test() + " fails on the bug-free Shelf with \"" + failure + "\", but its lesson says "
                        + "the message holds " + missing + ".");
    }

    private static List<String> notErroredUnder(GradedRun run, List<String> bugs) {
        if (!run.graded()) {
            return List.of(run.test() + " fails on the bug-free Shelf, but its lesson says it is red only under "
                    + bugs + ".");
        }
        List<String> findings = new ArrayList<>();
        bugs.stream().filter(bug -> run.verdictOf(bug).isEmpty())
                .forEach(bug -> findings.add(run.test() + ": " + bug + " did not run."));
        for (BugVerdict verdict : run.verdicts()) {
            Verdict documented = bugs.contains(verdict.bug()) ? Verdict.ERRORED : Verdict.CAUGHT;
            if (verdict.verdict() != documented) {
                findings.add(run.test() + ": under " + verdict.bug() + " the lesson says " + documented
                        + ", the run was " + verdict.verdict() + ".");
            }
        }
        return List.copyOf(findings);
    }
}
