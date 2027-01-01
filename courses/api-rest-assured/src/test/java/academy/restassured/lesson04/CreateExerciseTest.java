package academy.restassured.lesson04;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Lesson rest-assured/04-creating-resources, exercise 1.
 * Lesson text: courses/api-rest-assured/lessons/04-creating-resources.md#exercise
 */
class CreateExerciseTest {

    /**
     * Requirement: POST /books with a valid book of your own stores the book as sent, and answers as
     * courses/api-rest-assured/shelf/shelf-api.md#books says for a create. Use price 12.99.
     */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/04-creating-resources/exercise-1")
    void createdBookIsStoredAsSent(RequestSpecification systemUnderTest) {
        // Prediction for lesson 04: before you write the test, name three ways the stored book could differ
        // from the book you sent, while Shelf still answers 201.
        // Optional: nothing reads these lines, and a guess before the run makes its answer easier to remember.
        // 1.
        // 2.
        // 3.

        // TODO: write the test for the requirement above.
        fail("Not written yet: write the test for lesson 04, exercise 1"
                + " (rest-assured/04-creating-resources/exercise-1)");
    }
}
