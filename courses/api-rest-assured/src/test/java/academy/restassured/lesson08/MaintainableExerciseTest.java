package academy.restassured.lesson08;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Lesson rest-assured/08-maintainable-suites-and-final-project, exercise 1.
 * Lesson text: courses/api-rest-assured/lessons/08-maintainable-suites-and-final-project.md#exercise-1
 * Schema to complete: src/test/resources/schemas/book-page.schema.json
 */
class MaintainableExerciseTest {

    /**
     * Requirement: a page of books has the fields the specification shows. Every book on it follows the
     * book rules there. Write that as a schema. Validate GET /books?page=1&size=5 against it.
     */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-1")
    void pageMatchesSchema(RequestSpecification systemUnderTest) {
        // Prediction for lesson 08: next week's release changes this response. Name three changes that would
        // break a client and still answer 200.
        // Optional: nothing reads these lines, and a guess before the run makes its answer easier to remember.
        // 1.
        // 2.
        // 3.

        // TODO: write the test for the requirement above.
        fail("Not written yet: write the test for lesson 08, exercise 1"
                + " (rest-assured/08-maintainable-suites-and-final-project/exercise-1)");
    }
}
