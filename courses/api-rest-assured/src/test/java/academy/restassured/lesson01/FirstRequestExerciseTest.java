package academy.restassured.lesson01;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Lesson rest-assured/01-first-request, exercise 1.
 * Lesson text: courses/api-rest-assured/lessons/01-first-request.md#exercise
 */
class FirstRequestExerciseTest {

    /**
     * Requirement: GET /books/{id} for an id that does not exist returns 404.
     * The seed data has ids 1 to 25, so use 9999.
     */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/exercise-1")
    void unknownBookReturns404(RequestSpecification systemUnderTest) {
        // Prediction for lesson 01: before you write the test, name three wrong answers Shelf could give
        // for a book that does not exist, each of which a careless test would accept.
        // Optional: nothing reads these lines, and a guess before the run makes its answer easier to remember.
        // 1.
        // 2.
        // 3.

        // TODO: write the test for the requirement above.
        fail("Not written yet: write the test for lesson 01, exercise 1 (rest-assured/01-first-request/exercise-1)");
    }
}
