package academy.junit.fixtures;

import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import academy.junit.spi.CurrentBug;
import academy.junit.spi.ShelfAddress;
import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestTemplate;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestTemplateInvocationContext;
import org.junit.jupiter.api.extension.TestTemplateInvocationContextProvider;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Learner tests for the grading engine's own tests, run through a nested Launcher against
 * {@code StubServer}. Its {@code /shelf/answer} answers 404 on the bug-free Shelf and what the test
 * sets under each bug. Surefire never picks them up (no class name ends in Test), and some fail
 * on purpose.
 */
public final class GradedFixtures {

    private GradedFixtures() {
    }

    private static int answerStatus(RequestSpecification systemUnderTest) {
        return given().spec(systemUnderTest).get("/answer").statusCode();
    }

    /** A sharp exercise: an unknown thing must answer 404. */
    public static class Sharp {
        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void unknownThingIsNotFound(RequestSpecification systemUnderTest) {
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer");
        }
    }

    /** The same check for another item, for the parallel run. */
    public static class SharpToo {
        @Test
        @Lesson("rest-assured/02-response-bodies/exercise-1")
        @GradedAgainstBugs
        void unknownThingIsNotFoundEither(RequestSpecification systemUnderTest) {
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer");
        }
    }

    /** TEST-CONDITION-GRADER-07: passes, but never calls the Shelf. */
    public static class NeverCallsTheShelf {
        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void checksArithmetic() {
            assertEquals(2, 1 + 1);
        }
    }

    /** Expects 200 where the bug-free Shelf answers 404, so it fails on the bug-free Shelf. */
    public static class FailsOnTheCorrectBuild {
        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void expectsTheWrongStatus(RequestSpecification systemUnderTest) {
            assertEquals(200, answerStatus(systemUnderTest), "status of GET /answer");
        }
    }

    /** Crashes instead of asserting when the answer is not 404. */
    public static class CrashesUnderABug {
        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void crashesOnASurprise(RequestSpecification systemUnderTest) {
            if (answerStatus(systemUnderTest) != 404) {
                throw new IllegalStateException("did not expect this answer");
            }
        }
    }

    /** Hangs instead of asserting when the answer is not 404. */
    public static class HangsUnderABug {
        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void waitsForever(RequestSpecification systemUnderTest) throws InterruptedException {
            if (answerStatus(systemUnderTest) != 404) {
                Thread.sleep(30_000);
            }
        }
    }

    /** Aborts by assumption when the answer is not 404. */
    public static class AssumesUnderABug {
        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void assumesTheCorrectAnswer(RequestSpecification systemUnderTest) {
            Assumptions.assumeTrue(answerStatus(systemUnderTest) == 404, "the answer is 404");
        }
    }

    /** Its {@code @BeforeAll} fails under any bug, so the test does not run there. */
    public static class SetupFailsUnderABug {
        @BeforeAll
        static void setUp() {
            if (CurrentBug.get().isPresent()) {
                throw new IllegalStateException("setup failed under a bug");
            }
        }

        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void unknownThingIsNotFound(RequestSpecification systemUnderTest) {
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer");
        }
    }

    /** Sends one request on the test thread and one from a pool thread. */
    public static class SendsFromAnotherThread {
        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void bothAnswersAreNotFound(RequestSpecification systemUnderTest) {
            int here = answerStatus(systemUnderTest);
            int there = CompletableFuture.supplyAsync(() -> answerStatus(systemUnderTest)).join();

            assertEquals(List.of(404, 404), List.of(here, there), "status of GET /answer on both threads");
        }
    }

    /** Creates data in {@code @BeforeEach}; counts how often that ran. */
    public static class CreatesDataFirst {
        public static final AtomicInteger CREATED = new AtomicInteger();

        @BeforeEach
        void createABook(RequestSpecification systemUnderTest) {
            CREATED.incrementAndGet();
            given().spec(systemUnderTest).body("{}").post("/books");
        }

        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void unknownThingIsNotFound(RequestSpecification systemUnderTest) {
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer");
        }
    }

    /** A solution that borrows the bugs of rest-assured/01-first-request/exercise-1. */
    public static class Borrows {
        @Test
        @Lesson("rest-assured/01-first-request/solution-1")
        @GradedAgainstBugs(of = "rest-assured/01-first-request/exercise-1")
        void unknownThingIsNotFound(RequestSpecification systemUnderTest) {
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer");
        }
    }

    /** A repaired red test that borrows the bugs of rest-assured/01-first-request/exercise-1. */
    public static class Diagnosis {
        @Test
        @Lesson("rest-assured/01-first-request/red-test-1")
        @GradedAgainstBugs(of = "rest-assured/01-first-request/exercise-1")
        void unknownThingIsNotFound(RequestSpecification systemUnderTest) {
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer");
        }
    }

    /** The bad half of a pair: "not 200" lets a crash through. */
    public static class BadExampleFixture {
        @Test
        @Lesson("rest-assured/01-first-request/bad-and-good-example-1")
        @GradedAgainstBugs
        @BadExample
        void unknownThingIsNotOk(RequestSpecification systemUnderTest) {
            assertNotEquals(200, answerStatus(systemUnderTest), "status of GET /answer");
        }
    }

    /** Without {@code @Lesson} there is no item whose bugs could grade it, so it must be refused. */
    public static class GradedWithoutLesson {
        public static volatile boolean bodyRan;

        @Test
        @GradedAgainstBugs
        void graded() {
            bodyRan = true;
        }
    }

    /** A lesson test that is not graded; counts its runs. */
    public static class NotGraded {
        public static final AtomicInteger RUNS = new AtomicInteger();

        @Test
        @Lesson("rest-assured/01-first-request/example-1")
        void example(RequestSpecification systemUnderTest) {
            RUNS.incrementAndGet();
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer");
        }
    }

    /** A lesson test that throws after the static spec was set. */
    public static class Throws {
        @Test
        @Lesson("rest-assured/01-first-request/example-1")
        void throwsHalfWay() {
            throw new IllegalStateException("thrown on purpose");
        }
    }

    /** TEST-CONDITION-GRADER-08: requests through the static spec, an own specification and a reused builder. */
    public static class ThreeWaysToSend {
        static final RequestSpecBuilder REUSED = new RequestSpecBuilder().setBasePath("/shelf");

        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void everyWayFindsNothing() {
            String server = ShelfAddress.resolved().base();
            RequestSpecification own = new RequestSpecBuilder().setBaseUri(server).setBasePath("/shelf").build();

            int viaStatic = RestAssured.get("/answer?via=static").statusCode();
            int viaOwn = given(own).get("/answer?via=own").statusCode();
            int viaReused = given(REUSED.setBaseUri(server).build()).get("/answer?via=reused").statusCode();

            assertEquals(List.of(404, 404, 404), List.of(viaStatic, viaOwn, viaReused), "status of each request");
        }
    }

    /** TEST-CONDITION-GRADER-13: a repeated exercise; counts body runs. */
    public static class Repeated {
        public static final AtomicInteger RUNS = new AtomicInteger();

        @RepeatedTest(2)
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void repeated() {
            RUNS.incrementAndGet();
        }
    }

    /** A sharp parameterized exercise: every row expects an unknown thing to answer 404. */
    public static class SharpRows {
        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3})
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void unknownThingsAreNotFound(int row, RequestSpecification systemUnderTest) {
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer in row " + row);
        }
    }

    /**
     * A sharp parameterized exercise with {@code @GradedAgainstBugs} before {@code @Lesson}, so the grading
     * engine looks up its exercise before the lesson's own setup runs.
     */
    public static class GradedBeforeItsLesson {
        @ParameterizedTest
        @ValueSource(ints = {1, 2})
        @GradedAgainstBugs
        @Lesson("rest-assured/01-first-request/exercise-1")
        void rows(int row, RequestSpecification systemUnderTest) {
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer in row " + row);
        }
    }

    /** Every row calls the Shelf, and only the first row checks the answer. */
    public static class OneRowChecks {
        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3})
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void rows(int row, RequestSpecification systemUnderTest) {
            int status = answerStatus(systemUnderTest);
            if (row == 1) {
                assertEquals(404, status, "status of GET /answer in row 1");
            }
        }
    }

    /** Every row calls the Shelf and no row checks the answer. */
    public static class NoRowChecks {
        @ParameterizedTest
        @ValueSource(ints = {1, 2})
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void rows(int row, RequestSpecification systemUnderTest) {
            answerStatus(systemUnderTest);
        }
    }

    /** Row 1 checks the answer; row 2 crashes instead when the answer is not 404. */
    public static class OneRowChecksAndOneCrashes {
        @ParameterizedTest
        @ValueSource(ints = {1, 2})
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void rows(int row, RequestSpecification systemUnderTest) {
            int status = answerStatus(systemUnderTest);
            if (row == 2 && status != 404) {
                throw new IllegalStateException("row 2 did not expect this answer");
            }
            if (row == 1) {
                assertEquals(404, status, "status of GET /answer in row 1");
            }
        }
    }

    /** Every row crashes instead of asserting when the answer is not 404. */
    public static class EveryRowCrashesUnderABug {
        @ParameterizedTest
        @ValueSource(ints = {1, 2})
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void rows(int row, RequestSpecification systemUnderTest) {
            if (answerStatus(systemUnderTest) != 404) {
                throw new IllegalStateException("row " + row + " did not expect this answer");
            }
        }
    }

    /** Row 2 expects 200 where the bug-free Shelf answers 404, so that row fails on the bug-free Shelf. */
    public static class OneRowFailsOnTheCorrectBuild {
        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3})
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void rows(int row, RequestSpecification systemUnderTest) {
            assertEquals(row == 2 ? 200 : 404, answerStatus(systemUnderTest), "status of GET /answer in row " + row);
        }
    }

    /** Three rows of a quarter second each: every row fits a half-second limit, all three together do not. */
    public static class SlowRows {
        @ParameterizedTest
        @ValueSource(ints = {1, 2, 3})
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void rows(int row) throws InterruptedException {
            Thread.sleep(250);
        }
    }

    /** Row 1 checks the answer; row 2 hangs instead when the answer is not 404. */
    public static class OneRowChecksAndOneHangs {
        @ParameterizedTest
        @ValueSource(ints = {1, 2})
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void rows(int row, RequestSpecification systemUnderTest) throws InterruptedException {
            int status = answerStatus(systemUnderTest);
            if (row == 2 && status != 404) {
                Thread.sleep(30_000);
            }
            if (row == 1) {
                assertEquals(404, status, "status of GET /answer in row 1");
            }
        }
    }

    /** Its rows come from a source that crashes under a bug after the first row; no row checks. */
    public static class SourceCrashesUnderABug {
        static Stream<Integer> rowsThatCrashUnderABug() {
            return Stream.of(1, 2).map(row -> {
                if (row == 2 && CurrentBug.get().isPresent()) {
                    throw new IllegalStateException("the row source crashed under a bug");
                }
                return row;
            });
        }

        @ParameterizedTest
        @MethodSource("rowsThatCrashUnderABug")
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void rows(int row, RequestSpecification systemUnderTest) {
            answerStatus(systemUnderTest);
        }
    }

    /** An annotation of the lesson's own that carries {@code @ParameterizedTest}. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.METHOD)
    @ParameterizedTest
    public @interface Rows {
    }

    /** A sharp exercise whose rows are declared through an annotation of its own. */
    public static class OwnParameterizedAnnotation {
        @Rows
        @ValueSource(ints = {1, 2})
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void rows(int row, RequestSpecification systemUnderTest) {
            assertEquals(404, answerStatus(systemUnderTest), "status of GET /answer in row " + row);
        }
    }

    /** Provides one invocation for any test template. */
    public static final class OneInvocation implements TestTemplateInvocationContextProvider {
        @Override
        public boolean supportsTestTemplate(ExtensionContext context) {
            return true;
        }

        @Override
        public Stream<TestTemplateInvocationContext> provideTestTemplateInvocationContexts(ExtensionContext context) {
            return Stream.of(new PlainInvocation());
        }

        // An invocation with JUnit's defaults: no display name of its own and no extra extension.
        private static final class PlainInvocation implements TestTemplateInvocationContext {
        }
    }

    /** A test template that is not a parameterized test; counts body runs. */
    public static class OtherTemplate {
        public static final AtomicInteger RUNS = new AtomicInteger();

        @TestTemplate
        @ExtendWith(OneInvocation.class)
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void template() {
            RUNS.incrementAndGet();
        }
    }

    /** A test factory exercise; counts calls. */
    public static class Factory {
        public static final AtomicInteger RUNS = new AtomicInteger();

        @TestFactory
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        Stream<DynamicTest> tests() {
            RUNS.incrementAndGet();
            return Stream.of(DynamicTest.dynamicTest("one", () -> { }));
        }
    }
}
