package academy.restassured.lesson08;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;

/**
 * Reference repair for rest-assured/08-maintainable-suites-and-final-project/red-test-1: the schema lists
 * totalPages and allows extra fields. The exercise's reference schema does the same. Explanation:
 * courses/api-rest-assured/solutions/08-maintainable-suites-and-final-project.md
 */
class MaintainableDiagnosisSolutionTest {

    @Test
    @GradedAgainstBugs(of = "rest-assured/08-maintainable-suites-and-final-project/exercise-1")
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/red-test-1")
    void pageMatchesSchema(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
            .queryParam("page", 1)
            .queryParam("size", 5)
        .when()
            .get("/books")
        .then()
            .statusCode(200)
            .body(matchesJsonSchemaInClasspath("schemas/book-page.solution.schema.json"));
    }
}
