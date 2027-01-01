package academy.restassured.content;

import academy.core.event.Verdict;
import academy.restassured.content.GradedRunner.GradedRun;
import academy.restassured.content.KillMatrix.ProbeRow;
import academy.restassured.content.probes.ProbeFor;
import academy.shelf.bug.PlantedBug;
import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every planted bug the Shelf implements is caught by its own probe and by no other, so no two bugs
 * behave alike (docs/testing/test-design/content-and-lessons.md#planted-bug-proofs). The grading
 * engine runs each probe on the bug-free Shelf and under every bug; the fixtures are verdict tables
 * fed to the same judgment, never a planted bug.
 */
@ExtendWith(ProofShelf.class)
class KillMatrixTest {

    static final String FIRST = "lesson-01-missing-500";
    static final String SECOND = "lesson-01-missing-204";

    static KillMatrix matrix;

    @BeforeAll
    static void runEveryProbeUnderEveryBug() {
        List<String> bugs = Stream.of(PlantedBug.values()).map(PlantedBug::id).toList();
        Map<Class<?>, List<Method>> probes = GradedRunner.probeTests().stream()
                .collect(Collectors.groupingBy(Method::getDeclaringClass, LinkedHashMap::new, Collectors.toList()));
        matrix = new KillMatrix(bugs, probes.entrySet().stream().map(probe -> row(probe.getKey(), probe.getValue()))
                .toList());
        // The table is the record of this run's matrix, kept with the build output.
        System.out.println(matrix.table());
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-23")
    void everyPlantedBugIsCaughtByItsOwnProbeAlone() {
        assertThat(matrix.findings()).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-23")
    void twoBugsThatFailTheSameProbesAreReportedByName() {
        KillMatrix alike = new KillMatrix(List.of(FIRST, SECOND), List.of(
                new ProbeRow(FIRST, true, Map.of(FIRST, Verdict.CAUGHT, SECOND, Verdict.CAUGHT)),
                new ProbeRow(SECOND, true, Map.of(FIRST, Verdict.CAUGHT, SECOND, Verdict.CAUGHT))));

        List<String> findings = alike.findings();

        assertThat(findings).as(() -> "one finding, found " + findings).hasSize(1);
        assertThat(findings.getFirst()).as(() -> "the finding names both bugs: " + findings).contains(FIRST, SECOND);
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-23")
    void aProbeThatFailsOnTheCorrectBuildIsReported() {
        KillMatrix red = new KillMatrix(List.of(FIRST, SECOND), List.of(
                new ProbeRow(FIRST, false, Map.of()),
                new ProbeRow(SECOND, true, Map.of(FIRST, Verdict.ESCAPED, SECOND, Verdict.CAUGHT))));

        assertReportedOnce("The probe for " + FIRST, red.findings());
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-23")
    void aBugThatItsOwnProbeLetsThroughIsReported() {
        KillMatrix missed = new KillMatrix(List.of(FIRST, SECOND), List.of(
                new ProbeRow(FIRST, true, Map.of(FIRST, Verdict.ESCAPED, SECOND, Verdict.ESCAPED)),
                new ProbeRow(SECOND, true, Map.of(FIRST, Verdict.ESCAPED, SECOND, Verdict.CAUGHT))));

        assertReportedOnce(FIRST, missed.findings());
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-23")
    void aBugWithoutAProbeIsReported() {
        KillMatrix unprobed = new KillMatrix(List.of(FIRST, SECOND), List.of(
                new ProbeRow(SECOND, true, Map.of(FIRST, Verdict.ESCAPED, SECOND, Verdict.CAUGHT))));

        assertReportedOnce(FIRST, unprobed.findings());
    }

    private static void assertReportedOnce(String name, List<String> findings) {
        assertThat(findings).as(() -> "one finding about " + name + ", found " + findings).hasSize(1);
        assertThat(findings.getFirst()).as(() -> "the finding names " + name + ": " + findings).contains(name);
    }

    private static ProbeRow row(Class<?> probe, List<Method> tests) {
        String bug = Optional.ofNullable(probe.getAnnotation(ProbeFor.class)).map(ProbeFor::value)
                .orElseThrow(() -> new IllegalStateException(probe.getName() + " has no @ProbeFor naming its bug."));
        List<GradedRun> runs = tests.stream().map(GradedRunner::run).toList();
        Map<String, Verdict> underEachBug = new LinkedHashMap<>();
        runs.forEach(run -> run.verdicts().forEach(verdict -> underEachBug.put(verdict.bug(), verdict.verdict())));
        return new ProbeRow(bug, runs.stream().allMatch(GradedRun::graded), underEachBug);
    }
}
