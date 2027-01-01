package academy.restassured.lesson08;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;

/**
 * Lesson rest-assured/08-maintainable-suites-and-final-project, red test 1: a test someone else wrote, and
 * it is red. This item counts for nothing; the run checks your repair against the exercise's bugs only so that you
 * get a true answer.
 * Lesson text: courses/api-rest-assured/lessons/08-maintainable-suites-and-final-project.md#red-test
 * Its schema: src/test/resources/schemas/book-page-reading.schema.json
 */
class MaintainableDiagnosisTest {

    /**
     * Requirement: a page of books has the fields the specification shows. Every book on it follows the
     * book rules there. Source: courses/api-rest-assured/shelf/shelf-api.md#books
     */
    @Test
    @GradedAgainstBugs(of = "rest-assured/08-maintainable-suites-and-final-project/exercise-1")
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/red-test-1")
    void pageMatchesSchema(RequestSpecification systemUnderTest) {
        // DIAGNOSIS: replace this with one line: what is wrong, and where.

        given()
            .spec(systemUnderTest)
            .queryParam("page", 1)
            .queryParam("size", 5)
        .when()
            .get("/books")
        .then()
            .statusCode(200)
            .body(matchesJsonSchemaInClasspath("schemas/book-page-reading.schema.json"));
    }
}
