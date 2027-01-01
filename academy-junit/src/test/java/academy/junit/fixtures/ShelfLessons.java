package academy.junit.fixtures;

import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Learner tests for lesson 01 that the real engine grades against the real Shelf, with the
 * verdict lines each one earns. academy-server's GradedExerciseIT grades them on the Kalinka
 * server, InProcessShelfFallbackIT on the in-process Shelf, against the same lines. Surefire and
 * Failsafe never pick them up (the class name ends neither in Test nor in IT).
 */
public final class ShelfLessons {

    private ShelfLessons() {
    }

    /** Checks the status, the content type and the error code of an unknown book. */
    public static class Sharp {
        public static final List<String> VERDICTS = List.of("lesson-01-missing-200-empty=CAUGHT",
                "lesson-01-missing-500=CAUGHT", "lesson-01-missing-204=CAUGHT", "lesson-01-hidden-bug-1=CAUGHT");

        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void unknownBookIsNotFound(RequestSpecification systemUnderTest) {
            given().spec(systemUnderTest)
                    .get("/books/9999")
                    .then()
                    .statusCode(404)
                    .contentType("application/json")
                    .body("error", equalTo("BOOK_NOT_FOUND"));
        }
    }

    /** Only checks that an unknown book is not 200. */
    public static class NotTwoHundred {
        public static final List<String> VERDICTS = List.of("lesson-01-missing-200-empty=CAUGHT",
                "lesson-01-missing-500=ESCAPED", "lesson-01-missing-204=ESCAPED", "lesson-01-hidden-bug-1=ESCAPED");

        @Test
        @Lesson("rest-assured/01-first-request/exercise-1")
        @GradedAgainstBugs
        void unknownBookIsNotOk(RequestSpecification systemUnderTest) {
            given().spec(systemUnderTest).get("/books/9999").then().statusCode(not(200));
        }
    }

    /** The bad half of the bad-versus-good pair: it asserts nothing about the answer. */
    public static class AssertsNothing {
        public static final List<String> VERDICTS = List.of("lesson-01-book-get-500=ESCAPED",
                "lesson-01-book-get-text-plain=ESCAPED");

        @Test
        @Lesson("rest-assured/01-first-request/bad-and-good-example-1")
        @GradedAgainstBugs
        @BadExample
        void responseIsNotNull(RequestSpecification systemUnderTest) {
            Response response = given().spec(systemUnderTest).get("/books/1");
            assertNotNull(response);
        }
    }
}
