package academy.restassured.content;

import academy.core.event.Verdict;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The kill matrix of the planted bugs: each probe's result on the bug-free Shelf and its verdict under
 * every bug. A bug caught only by its own probe behaves like no other bug. The verdicts are the
 * grading engine's; this record only compares them.
 */
record KillMatrix(List<String> bugs, List<ProbeRow> probes) {

    /** One probe: the bug it is written for, whether it was graded, and its verdict under each bug. */
    record ProbeRow(String probeFor, boolean greenOnCorrectBuild, Map<String, Verdict> underEachBug) {

        Optional<Verdict> under(String bug) {
            return Optional.ofNullable(underEachBug.get(bug));
        }
    }

    List<String> findings() {
        List<String> findings = new ArrayList<>();
        probes.stream().filter(probe -> !probe.greenOnCorrectBuild())
                .forEach(probe -> findings.add("The probe for " + probe.probeFor() + " fails on the bug-free Shelf, "
                        + "so no bug ran against it. A probe passes on the bug-free Shelf."));
        bugs.forEach(bug -> ownProbeFinding(bug).ifPresent(findings::add));
        for (int first = 0; first < bugs.size(); first++) {
            for (int second = first + 1; second < bugs.size(); second++) {
                if (column(bugs.get(first)).equals(column(bugs.get(second)))) {
                    findings.add(bugs.get(first) + " and " + bugs.get(second) + " fail the same probes, so nothing "
                            + "tells them apart. Make each change a different behavior.");
                }
            }
        }
        return List.copyOf(findings);
    }

    /** A Markdown table: one row per probe, a column for the bug-free Shelf and one per bug. */
    String table() {
        List<String> lines = new ArrayList<>();
        lines.add("| Probe for | bug-free Shelf | " + String.join(" | ", bugs) + " |");
        lines.add("|---|---|" + "---|".repeat(bugs.size()));
        for (ProbeRow probe : probes) {
            String cells = bugs.stream().map(bug -> cell(probe.under(bug)))
                    .collect(Collectors.joining(" | "));
            lines.add("| " + probe.probeFor() + " | " + (probe.greenOnCorrectBuild() ? "passes" : "fails") + " | "
                    + cells + " |");
        }
        return String.join(System.lineSeparator(), lines);
    }

    private Optional<String> ownProbeFinding(String bug) {
        Optional<ProbeRow> own = probes.stream().filter(probe -> probe.probeFor().equals(bug)).findFirst();
        if (own.isEmpty()) {
            return Optional.of(bug + " has no probe. Add a probe class for it.");
        }
        Optional<Verdict> verdict = own.get().under(bug);
        if (!own.get().greenOnCorrectBuild() || verdict.equals(Optional.of(Verdict.CAUGHT))) {
            return Optional.empty();
        }
        return Optional.of("The probe for " + bug + " does not catch it (" + cell(verdict) + "). A probe fails under "
                + "its own bug by an assertion.");
    }

    private List<String> column(String bug) {
        return probes.stream().map(probe -> cell(probe.under(bug))).toList();
    }

    private static String cell(Optional<Verdict> verdict) {
        return verdict.map(found -> switch (found) {
            case CAUGHT -> "caught";
            case ESCAPED -> "passes";
            case ERRORED -> "error";
        }).orElse("did not run");
    }
}
