package academy.restassured.content;

import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import academy.restassured.content.DocumentedRed.ErrorsUnder;
import academy.restassured.content.DocumentedRed.OnTheCorrectBuild;
import academy.restassured.content.GradedRunner.GradedRun;
import academy.shelf.bug.PlantedBug;
import academy.testkit.FrontMatter;
import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The planted-bug proofs (docs/testing/test-design/content-and-lessons.md#planted-bug-proofs).
 * Each served reference solution catches every bug by assertion, and each served bad example
 * misses one, with the catalog's hint. Each red test ships red as its lesson says, and its
 * reference repair catches every bug. They run every bug the Shelf implements, on the class's
 * own Shelf, and read every verdict from what the grading engine published.
 */
@ExtendWith(ProofShelf.class)
class PlantedBugProofIT {

    static final String FIXTURES = "academy.restassured.content.fixtures.";
    static final Path COURSE = RepoRoot.find().resolve("courses/api-rest-assured");
    static final Path CATALOG = RepoRoot.find().resolve(BugCatalog.FILE);

    /** How each lesson's red test is red, in the lesson's own words (TEST-CONDITION-CONTENT-20). */
    static final Map<String, DocumentedRed> DOCUMENTED = Map.of(
            "rest-assured/01-first-request/red-test-1", new OnTheCorrectBuild(
                    List.of("Expected status code <404> but was <400>")),
            "rest-assured/02-response-bodies/red-test-1", new ErrorsUnder(
                    List.of("lesson-02-isbn-dropped", "lesson-02-stock-as-string")),
            "rest-assured/03-collections-and-pagination/red-test-1", new OnTheCorrectBuild(
                    List.of("JSON path items.size() doesn't match.", "Expected: <7>", "Actual: <4>")),
            "rest-assured/04-creating-resources/red-test-1", new OnTheCorrectBuild(
                    List.of("JSON path price doesn't match.", "Expected: <12.99>", "Actual: <12.99F>")),
            "rest-assured/05-negative-and-boundary-tests/red-test-1", new OnTheCorrectBuild(
                    List.of("Expected status code <400> but was <201>")),
            "rest-assured/06-updates-deletes-and-isolation/red-test-1", new OnTheCorrectBuild(
                    List.of("Expected status code <200> but was <404>")),
            "rest-assured/07-authentication-and-authorization/red-test-1", new OnTheCorrectBuild(
                    List.of("Expected status code <403> but was <401>")),
            "rest-assured/08-maintainable-suites-and-final-project/red-test-1", new OnTheCorrectBuild(List.of(
                    "error: object instance has properties which are not allowed by the schema: [\"totalPages\"]",
                    "instance: {\"pointer\":\"\"}", "keyword: \"additionalProperties\"",
                    "unwanted: [\"totalPages\"]")));

    /** A reference solution's run: its own item, the item whose bugs it borrows, and the run. */
    private record SolutionRun(String lesson, String item, GradedRun run) {
    }

    static List<Method> lessonTests;
    static List<SolutionRun> solutions;
    static List<SolutionRun> shippedDiagnoses;
    static List<GradedRun> badExamples;

    @BeforeAll
    static void runTheServedProofs() {
        Set<String> implemented = Stream.of(PlantedBug.values()).map(PlantedBug::id).collect(Collectors.toSet());
        List<String> served = BugCatalog.read(CATALOG).itemsServedBy(implemented);
        lessonTests = GradedRunner.lessonTests();
        List<Method> borrowing = lessonTests.stream()
                .filter(test -> test.isAnnotationPresent(GradedAgainstBugs.class)
                        && served.contains(test.getAnnotation(GradedAgainstBugs.class).of()))
                .toList();
        solutions = borrowing.stream().filter(test -> !GradedRunner.isShippedDiagnosis(test))
                .map(PlantedBugProofIT::solutionRun).toList();
        shippedDiagnoses = borrowing.stream().filter(GradedRunner::isShippedDiagnosis)
                .map(PlantedBugProofIT::solutionRun).toList();
        badExamples = lessonTests.stream()
                .filter(test -> test.isAnnotationPresent(BadExample.class)
                        && served.contains(test.getAnnotation(Lesson.class).value()))
                .map(GradedRunner::run)
                .toList();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-05")
    void everyServedSolutionIsGraded() {
        assertNoFindings(solutions.stream().map(SolutionRun::run).toList(), BugProofs::notGraded);
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-05")
    void aSolutionThatFailsOnTheCorrectBuildIsNotGraded() {
        GradedRun run = GradedRunner.run(fixture("FailsOnTheCorrectBuild", "solution"));

        assertReportedOnce("FailsOnTheCorrectBuild", BugProofs.notGraded(run));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-05")
    void everyServedSolutionCatchesEveryBugOfItsItem() {
        assertThat(solutions).as("no served exercise has a reference solution").isNotEmpty();
        List<String> findings = new ArrayList<>();
        solutions.forEach(solution ->
                findings.addAll(BugProofs.notCaught(solution.run(), bugsOf(solution.item()))));

        assertThat(findings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-05")
    void aSolutionThatLetsTheHiddenBugEscapeIsReported() {
        GradedRun run = GradedRunner.run(fixture("LetsTheHiddenBugEscape", "solution"));

        assertReportedOnce("lesson-01-hidden-bug-1",
                BugProofs.notCaught(run, bugsOf("rest-assured/01-first-request/exercise-1")));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-05")
    void aBugThatDidNotRunIsReported() {
        List<String> withAnExtraBug = new ArrayList<>(bugsOf("rest-assured/01-first-request/exercise-1"));
        withAnExtraBug.add("lesson-01-not-in-the-registry");

        assertReportedOnce("lesson-01-not-in-the-registry",
                BugProofs.notCaught(solutionOf("rest-assured/01-first-request/exercise-1"), withAnExtraBug));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-06")
    void everyServedBadExampleMissesABug() {
        assertNoFindings(badExamples, run -> Stream.concat(BugProofs.notGraded(run).stream(),
                BugProofs.missesNothing(run).stream()).toList());
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-06")
    void aBadExampleThatCatchesEveryBugIsReported() {
        GradedRun run = GradedRunner.run(fixture("BadExampleThatCatchesEverything", "bad"));

        assertReportedOnce("BadExampleThatCatchesEverything", BugProofs.missesNothing(run));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-06")
    void theHintShownForEveryMissedBugIsTheCatalogHint() {
        BugCatalog catalog = BugCatalog.read(CATALOG);

        assertNoFindings(badExamples, run -> BugProofs.hintsUnlikeTheCatalog(run, catalog));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-06")
    void aHintThatDiffersFromTheCatalogIsReported(@TempDir Path folder) throws IOException {
        String text = Files.readString(CATALOG);
        Path changed = Files.writeString(folder.resolve(CATALOG.getFileName()),
                text.replace("The body came back as plain text, not JSON.", "The body looked odd."));

        GradedRun lessonOneBadExample = badExamples.stream()
                .filter(run -> run.test().equals("FirstRequestExamplesTest#bad_responseIsNotNull"))
                .findFirst().orElseThrow();

        assertReportedOnce("lesson-01-book-get-text-plain",
                BugProofs.hintsUnlikeTheCatalog(lessonOneBadExample, BugCatalog.read(changed)));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-08")
    void noServedBugEndsInAnError() {
        assertNoFindings(solutions.stream().map(SolutionRun::run).toList(), BugProofs::crashed);
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-08")
    void aSolutionThatCrashesUnderTheBugsIsReportedForEachBug() {
        GradedRun run = GradedRunner.run(fixture("CrashesUnderTheBugs", "solution"));

        assertThat(BugProofs.crashed(run))
                .as(() -> "one finding per bug of rest-assured/01-first-request/exercise-1: " + BugProofs.crashed(run))
                .hasSize(bugsOf("rest-assured/01-first-request/exercise-1").size());
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-09")
    void everySolutionItemOfTheLessonsHasACompiledSolution() {
        assertThat(BugProofs.solutionsMissing(itemsOfType("solution"), solved())).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-09")
    void aSolutionItemWithoutASolutionTestIsReported() {
        List<String> withAnExtraItem = new ArrayList<>(itemsOfType("solution"));
        withAnExtraItem.add("rest-assured/01-first-request/solution-9");

        assertReportedOnce("rest-assured/01-first-request/solution-9",
                BugProofs.solutionsMissing(withAnExtraItem, solved()));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-09")
    void everySolutionWhoseBugsAreServedPasses() {
        assertNoFindings(solutions.stream().map(SolutionRun::run).toList(), BugProofs::failing);
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-09")
    void aSolutionThatFailsIsReported() {
        GradedRun run = GradedRunner.run(fixture("FailsOnTheCorrectBuild", "solution"));

        assertReportedOnce("FailsOnTheCorrectBuild", BugProofs.failing(run));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-20")
    void theShippedDiagnosesAreTheDocumentedOnes() {
        assertThat(shippedDiagnoses.stream().map(SolutionRun::lesson).collect(Collectors.toSet()))
                .as("the red tests documented here, and the ones the lessons ship")
                .isEqualTo(DOCUMENTED.keySet());
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-20")
    void everyShippedDiagnosisIsRedAsItsLessonSays() {
        assertThat(shippedDiagnoses).as("no served exercise has a red test").isNotEmpty();
        List<String> findings = new ArrayList<>();
        shippedDiagnoses.stream().filter(diagnosis -> DOCUMENTED.containsKey(diagnosis.lesson()))
                .forEach(diagnosis -> findings.addAll(
                        BugProofs.notRedAsDocumented(diagnosis.run(), DOCUMENTED.get(diagnosis.lesson()))));

        assertThat(findings).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-20")
    void aDiagnosisThatFailsOnTheCorrectBuildWithItsDocumentedMessageIsRedAsDocumented() {
        GradedRun run = GradedRunner.run(fixture("FailsOnTheCorrectBuild", "solution"));

        assertThat(BugProofs.notRedAsDocumented(run,
                new OnTheCorrectBuild(List.of("Expected status code <200> but was <404>")))).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-20")
    void aDiagnosisThatFailsWithAnotherMessageIsReported() {
        GradedRun run = GradedRunner.run(fixture("FailsOnTheCorrectBuild", "solution"));

        assertReportedOnce("FailsOnTheCorrectBuild", BugProofs.notRedAsDocumented(run,
                new OnTheCorrectBuild(List.of("Expected status code <404> but was <400>"))));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-20")
    void aDiagnosisRedWithOtherNumbersIsReported() {
        GradedRun diagnosis = shippedDiagnoses.stream()
                .filter(shipped -> shipped.lesson()
                        .equals("rest-assured/03-collections-and-pagination/red-test-1"))
                .map(SolutionRun::run).findFirst().orElseThrow();

        assertReportedOnce(diagnosis.test(), BugProofs.notRedAsDocumented(diagnosis, new OnTheCorrectBuild(
                List.of("JSON path items.size() doesn't match.", "Expected: <8>", "Actual: <5>"))));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-20")
    void aDiagnosisThatPassesOnTheCorrectBuildIsReported() {
        GradedRun green = solutionOf("rest-assured/01-first-request/exercise-1");

        assertReportedOnce(green.test(), BugProofs.notRedAsDocumented(green,
                new OnTheCorrectBuild(List.of("Expected status code <404> but was <400>"))));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-20")
    void aDiagnosisThatErrorsUnderEachNamedBugIsRedAsDocumented() {
        GradedRun run = GradedRunner.run(fixture("CrashesUnderTheBugs", "solution"));

        assertThat(BugProofs.notRedAsDocumented(run,
                new ErrorsUnder(bugsOf("rest-assured/01-first-request/exercise-1")))).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-20")
    void aDiagnosisThatErrorsUnderABugItsLessonDoesNotNameIsReported() {
        GradedRun run = GradedRunner.run(fixture("CrashesUnderTheBugs", "solution"));
        List<String> bugs = bugsOf("rest-assured/01-first-request/exercise-1");

        assertReportedOnce(bugs.getFirst(),
                BugProofs.notRedAsDocumented(run, new ErrorsUnder(bugs.subList(1, bugs.size()))));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-21")
    void everyDiagnosisOfTheLessonsHasOneReferenceRepair() {
        assertThat(BugProofs.repairsMissing(itemsOfType("red-test"), repaired())).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-21")
    void aDiagnosisWithoutAReferenceRepairIsReported() {
        List<String> withAnExtraItem = new ArrayList<>(itemsOfType("red-test"));
        withAnExtraItem.add("rest-assured/01-first-request/red-test-9");

        assertReportedOnce("rest-assured/01-first-request/red-test-9",
                BugProofs.repairsMissing(withAnExtraItem, repaired()));
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-21")
    void everyReferenceRepairPassesOnTheCorrectBuild() {
        assertNoFindings(repairs().stream().map(SolutionRun::run).toList(), BugProofs::failing);
    }

    @Test
    @TestCase("TEST-CONDITION-CONTENT-21")
    void everyReferenceRepairCatchesEveryBugOfItsExerciseByAssertion() {
        List<SolutionRun> repairs = repairs();
        assertThat(repairs).as("no red test has a reference repair").isNotEmpty();
        List<String> findings = new ArrayList<>();
        repairs.forEach(repair -> findings.addAll(BugProofs.notCaught(repair.run(), bugsOf(repair.item()))));

        assertThat(findings).isEmpty();
    }

    private static void assertNoFindings(List<GradedRun> runs, Function<GradedRun, List<String>> check) {
        assertThat(runs).as("no served run to check").isNotEmpty();
        assertThat(runs.stream().flatMap(run -> check.apply(run).stream()).toList()).isEmpty();
    }

    private static void assertReportedOnce(String name, List<String> findings) {
        assertThat(findings).as(() -> "one finding about " + name + ", found " + findings).hasSize(1);
        assertThat(findings.getFirst()).as(() -> "the finding names " + name + ": " + findings).contains(name);
    }

    private static List<String> bugsOf(String item) {
        return PlantedBug.of(item).stream().map(PlantedBug::id).toList();
    }

    private static GradedRun solutionOf(String item) {
        return solutions.stream().filter(solution -> solution.item().equals(item)).map(SolutionRun::run).findFirst()
                .orElseThrow(() -> new IllegalStateException("no reference solution runs for " + item));
    }

    private static Method fixture(String simpleName, String methodName) {
        return GradedRunner.testMethod(FIXTURES + simpleName, methodName);
    }

    private static SolutionRun solutionRun(Method test) {
        return new SolutionRun(test.getAnnotation(Lesson.class).value(),
                test.getAnnotation(GradedAgainstBugs.class).of(),
                GradedRunner.run(test));
    }

    private static List<SolutionRun> repairs() {
        return solutions.stream().filter(solution -> GradedRunner.isDiagnosis(solution.lesson())).toList();
    }

    private static List<String> repaired() {
        return repairs().stream().map(SolutionRun::lesson).toList();
    }

    private static Set<String> solved() {
        return lessonTests.stream().filter(test -> test.getDeclaringClass().getSimpleName().endsWith("SolutionTest"))
                .filter(test -> test.isAnnotationPresent(Lesson.class))
                .map(test -> test.getAnnotation(Lesson.class).value())
                .collect(Collectors.toSet());
    }

    private static List<String> itemsOfType(String type) {
        try (Stream<Path> files = Files.list(COURSE.resolve("lessons"))) {
            return files.filter(file -> file.getFileName().toString().endsWith(".md")).sorted()
                    .map(FrontMatter::read)
                    .flatMap(lesson -> lesson.items().stream())
                    .filter(item -> item.type().equals(type))
                    .map(FrontMatter.Item::id)
                    .toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot list the lessons of " + COURSE, unreadable);
        }
    }
}
