package academy.restassured.lesson01;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

/**
 * Lesson rest-assured/01-first-request, red test 1: a test someone else wrote, and it is red. This item
 * counts for nothing; the run checks your repair against the exercise's bugs only so that you get a true answer.
 * Lesson text: courses/api-rest-assured/lessons/01-first-request.md#red-test
 */
class FirstRequestDiagnosisTest {

    /**
     * Requirement: GET /books/{id} for an id that does not exist returns 404.
     * Run it, read the failure, write your diagnosis, then repair the test.
     */
    @Test
    @GradedAgainstBugs(of = "rest-assured/01-first-request/exercise-1")
    @Lesson("rest-assured/01-first-request/red-test-1")
    void unknownBookReturns404(RequestSpecification systemUnderTest) {
        // DIAGNOSIS: replace this with one line: what is wrong, and where.

        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/none")
        .then()
            .statusCode(404);
    }
}
