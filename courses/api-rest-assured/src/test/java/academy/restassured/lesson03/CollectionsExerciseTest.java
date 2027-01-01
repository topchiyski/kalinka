package academy.restassured.lesson03;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Lesson rest-assured/03-collections-and-pagination, exercise 1.
 * Lesson text: courses/api-rest-assured/lessons/03-collections-and-pagination.md#exercise
 */
class CollectionsExerciseTest {

    /**
     * Requirement: GET /books?page=4&size=7 returns the last page of the 25 seed books.
     * The page is exactly as courses/api-rest-assured/shelf/shelf-api.md#books defines a page of books.
     */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/03-collections-and-pagination/exercise-1")
    void lastPageWithSizeSeven(RequestSpecification systemUnderTest) {
        // Prediction for lesson 03: before you write the test, name three ways the last page
        // could be wrong and still look fine.
        // Optional: nothing reads these lines, and a guess before the run makes its answer easier to remember.
        // 1.
        // 2.
        // 3.

        // TODO: write the test for the requirement above.
        fail("Not written yet: write the test for lesson 03, exercise 1"
                + " (rest-assured/03-collections-and-pagination/exercise-1)");
    }
}
