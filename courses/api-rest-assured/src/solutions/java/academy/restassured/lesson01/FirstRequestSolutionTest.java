package academy.restassured.lesson01;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

/**
 * Reference solution for rest-assured/01-first-request/exercise-1.
 * Explanation: courses/api-rest-assured/solutions/01-first-request.md
 */
class FirstRequestSolutionTest {

    @Test
    @GradedAgainstBugs(of = "rest-assured/01-first-request/exercise-1")
    @Lesson("rest-assured/01-first-request/solution-1")
    void unknownBookReturns404(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/9999")
        .then()
            .statusCode(404);
    }
}
