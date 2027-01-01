package academy.restassured.lesson06;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Lesson rest-assured/06-updates-deletes-and-isolation, exercise 1.
 * Lesson text: courses/api-rest-assured/lessons/06-updates-deletes-and-isolation.md#exercise
 */
class UpdateExerciseTest {

    /**
     * Requirement: a PATCH changes only the fields it sends, and sets each of them to the value sent.
     * Create your own book with stock 5 and the tag "keep-me". Send a PATCH with only {"stock": 0}.
     * Then send a PATCH with only {"tags": ["keep-me"]}.
     */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/06-updates-deletes-and-isolation/exercise-1")
    void patchChangesOnlyTheFieldsItSends(RequestSpecification systemUnderTest) {
        // Prediction for lesson 06: name three things that could happen to the stored book that the 200 reply
        // to the stock PATCH would not show.
        // Optional: nothing reads these lines, and a guess before the run makes its answer easier to remember.
        // 1.
        // 2.
        // 3.

        // TODO: write the test for the requirement above.
        fail("Not written yet: write the test for lesson 06, exercise 1"
                + " (rest-assured/06-updates-deletes-and-isolation/exercise-1)");
    }
}
