package academy.restassured.content;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import academy.restassured.content.TwentyRuns.Check;
import academy.restassured.content.TwentyRuns.FirstRed;
import academy.shelf.bug.PlantedBug;
import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the Shelf serves is green on the bug-free Shelf in one JVM.
 * The lesson examples and the reference solutions pass twenty times in a row, and each probe is graded on
 * its one run (docs/testing/test-design/content-and-lessons.md#planted-bug-proofs). The examples the Shelf
 * cannot serve yet are listed, and the list only shrinks.
 */
@ExtendWith(ProofShelf.class)
class TwentyRunsGreenTest {

    static final Path UNSERVED = RepoRoot.find()
            .resolve("courses/api-rest-assured/src/content/resources/unserved-examples.txt");
    static final String FIXTURES = "academy.restassured.content.fixtures.";
    static final Pattern EXAMPLE = Pattern.compile("[a-z][a-z0-9-]*/[0-9]{2}-[a-z0-9-]+/example-[1-9][0-9]*");
    static final String SERVED_EXAMPLE = "academy.restassured.lesson01.FirstRequestExamplesTest#existingBookReturns200";

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void everyServedCheckIsGreenOnEachOfItsRuns() {
        List<Check> checks = servedChecks();

        assertThat(checks).as("nothing served to run").isNotEmpty();

        Optional<FirstRed> firstRed = TwentyRuns.firstRed(checks);

        assertThat(firstRed).as("the first check that was red, its run and why").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void aShippedDiagnosisIsNotAmongTheChecks() {
        Set<String> shippedRed = GradedRunner.lessonTests().stream().filter(GradedRunner::isShippedDiagnosis)
                .map(GradedRunner::nameOf).collect(Collectors.toSet());

        assertThat(shippedRed).as("no red test ships red").isNotEmpty();
        assertThat(servedChecks().stream().map(Check::name).filter(shippedRed::contains).toList())
                .as("a red test ships red on purpose, so it is never a check that must pass").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void aTestThatFailsOnItsSeventhRunIsNamedWithThatRun() {
        Check fixture = Check.passesTwentyTimes("RedOnTheSeventhRun", fixture("RedOnTheSeventhRun", "example"));

        Optional<String> firstRed = whereRed(fixture);

        assertThat(firstRed).as("the first red check and the run it was red on")
                .contains("RedOnTheSeventhRun on run 7");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void aCheckThatRunsOnceIsNotRunASecondTime() {
        Check fixture = Check.gradedOnce("RedFromTheSecondRun", fixture("RedFromTheSecondRun", "solution"));

        Optional<String> firstRed = whereRed(fixture);

        assertThat(firstRed).as("a second run, which is red by design").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void aProbeThatIsNotGradedIsNamedWithItsOneRun() {
        Check fixture = Check.gradedOnce("FailsOnTheCorrectBuild", fixture("FailsOnTheCorrectBuild", "solution"));

        Optional<String> firstRed = whereRed(fixture);

        assertThat(firstRed).as("the probe that is not graded, named with its one run")
                .contains("FailsOnTheCorrectBuild on run 1");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void aProbeThatIsNotGradedIsReportedWithTheReason() {
        Check fixture = Check.gradedOnce("FailsOnTheCorrectBuild", fixture("FailsOnTheCorrectBuild", "solution"));

        FirstRed red = TwentyRuns.firstRed(List.of(fixture)).orElseThrow();

        assertThat(red.verdict()).as(() -> "the verdict in " + red).isEqualTo("not graded");
        assertThat(red.reason()).as(() -> "the reason in " + red).contains("Expected status code <200> but was <404>");
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void onlyTheProbesRunOnce() {
        Set<String> probes = GradedRunner.probeTests().stream().map(GradedRunner::nameOf).collect(Collectors.toSet());

        List<String> miscounted = servedChecks().stream()
                .filter(check -> (check.runs() == 1) != probes.contains(check.name()))
                .map(check -> check.name() + " runs " + check.runs() + " times")
                .toList();

        assertThat(miscounted).as("a probe runs once, every other check twenty times").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void everyUnservedExampleStillFails() {
        assertThat(passingListed(UnservedList.read(UNSERVED))).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void aListedExampleThatPassesIsReported(@TempDir Path folder) throws IOException {
        UnservedList longer = UnservedList.read(Files.writeString(folder.resolve(UNSERVED.getFileName()),
                Files.readString(UNSERVED) + SERVED_EXAMPLE + " rest-assured/01-first-request/example-1\n"));

        assertReportedOnce(SERVED_EXAMPLE, passingListed(longer));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void everyUnservedLineNamesAnExampleOfItsItem() {
        assertThat(misnamed(UnservedList.read(UNSERVED))).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-24")
    void aListedExampleThatDoesNotExistIsReported(@TempDir Path folder) throws IOException {
        String missing = "academy.restassured.lesson03.CollectionsExamplesTest#noSuchExample";
        UnservedList longer = UnservedList.read(Files.writeString(folder.resolve(UNSERVED.getFileName()),
                Files.readString(UNSERVED) + missing + " rest-assured/03-collections-and-pagination/example-1\n"));

        assertReportedOnce(missing, misnamed(longer));
    }

    private static List<Check> servedChecks() {
        Set<String> implemented = Stream.of(PlantedBug.values()).map(PlantedBug::id).collect(Collectors.toSet());
        List<String> served = BugCatalog.read(RepoRoot.find().resolve(BugCatalog.FILE))
                .itemsServedBy(implemented);
        Set<String> unserved = UnservedList.read(UNSERVED).keys();
        List<Check> checks = new ArrayList<>();
        examples().forEach((key, example) -> {
            if (!unserved.contains(key)) {
                checks.add(Check.passesTwentyTimes(key, example));
            }
        });
        GradedRunner.lessonTests().stream()
                .filter(test -> test.isAnnotationPresent(GradedAgainstBugs.class)
                        && served.contains(test.getAnnotation(GradedAgainstBugs.class).of())
                        && !GradedRunner.isShippedDiagnosis(test))
                .forEach(solution -> checks.add(Check.passesTwentyTimes(GradedRunner.nameOf(solution), solution)));
        GradedRunner.probeTests()
                .forEach(probe -> checks.add(Check.gradedOnce(GradedRunner.nameOf(probe), probe)));
        return List.copyOf(checks);
    }

    private static List<String> passingListed(UnservedList unserved) {
        Map<String, Method> examples = examples();
        return unserved.entries().stream()
                .filter(entry -> examples.containsKey(entry.key())
                        && GradedRunner.run(examples.get(entry.key())).passed())
                .map(entry -> where(unserved, entry) + entry.key()
                        + " passes on the bug-free Shelf now. Delete the line.")
                .toList();
    }

    private static List<String> misnamed(UnservedList unserved) {
        Map<String, Method> examples = examples();
        List<String> findings = new ArrayList<>();
        for (UnservedList.Entry entry : unserved.entries()) {
            Method example = examples.get(entry.key());
            if (example == null) {
                findings.add(where(unserved, entry) + entry.key() + " is not an example test of the lessons.");
            } else if (!example.getAnnotation(Lesson.class).value().equals(entry.item())) {
                findings.add(where(unserved, entry) + entry.key() + " is " + example.getAnnotation(Lesson.class).value()
                        + ", not " + entry.item() + ".");
            }
        }
        return List.copyOf(findings);
    }

    private static String where(UnservedList unserved, UnservedList.Entry entry) {
        return unserved.file().getFileName() + " line " + entry.line() + ": ";
    }

    private static Map<String, Method> examples() {
        return GradedRunner.lessonTests().stream()
                .filter(test -> test.isAnnotationPresent(Lesson.class)
                        && EXAMPLE.matcher(test.getAnnotation(Lesson.class).value()).matches())
                .collect(Collectors.toMap(TwentyRunsGreenTest::keyOf, Function.identity(), (first, second) -> first,
                        LinkedHashMap::new));
    }

    private static Optional<String> whereRed(Check check) {
        return TwentyRuns.firstRed(List.of(check)).map(red -> red.check() + " on run " + red.run());
    }

    private static Method fixture(String simpleName, String methodName) {
        return GradedRunner.testMethod(FIXTURES + simpleName, methodName);
    }

    private static String keyOf(Method test) {
        return test.getDeclaringClass().getName() + "#" + test.getName();
    }

    private static void assertReportedOnce(String name, List<String> findings) {
        assertThat(findings).as(() -> "one finding about " + name + ", found " + findings).hasSize(1);
        assertThat(findings.getFirst()).as(() -> "the finding names " + name + ": " + findings).contains(name);
    }
}
