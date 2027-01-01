package academy.restassured.lesson02;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * Reference repair for rest-assured/02-response-bodies/red-test-1.
 * Explanation: courses/api-rest-assured/solutions/02-response-bodies.md
 */
class ResponseBodyDiagnosisSolutionTest {

    @Test
    @GradedAgainstBugs(of = "rest-assured/02-response-bodies/exercise-1")
    @Lesson("rest-assured/02-response-bodies/red-test-1")
    void bookThreeHasExactValues(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/3")
        .then()
            .statusCode(200)
            .body("title", equalTo("Boundaries and Other Lies"))
            .body("author", equalTo("Petar Kolev"))
            .body("isbn", equalTo("9780000000003"))
            .body("stock", equalTo(7));
    }
}
