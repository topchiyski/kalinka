package academy.restassured.lesson02;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Lesson rest-assured/02-response-bodies, exercise 1.
 * Lesson text: courses/api-rest-assured/lessons/02-response-bodies.md#exercise
 */
class ResponseBodyExerciseTest {

    /**
     * Requirement: GET /books/3 returns book 3 exactly as the seed data says:
     * title, author, isbn and stock. See courses/api-rest-assured/shelf/shelf-api.md#seed-data
     */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/02-response-bodies/exercise-1")
    void bookThreeHasExactValues(RequestSpecification systemUnderTest) {
        // Prediction for lesson 02: before you write the test, book 3 comes back with every field present.
        // Name three ways its data could still be wrong.
        // Optional: nothing reads these lines, and a guess before the run makes its answer easier to remember.
        // 1.
        // 2.
        // 3.

        // TODO: write the test for the requirement above.
        fail("Not written yet: write the test for lesson 02, exercise 1 (rest-assured/02-response-bodies/exercise-1)");
    }
}
