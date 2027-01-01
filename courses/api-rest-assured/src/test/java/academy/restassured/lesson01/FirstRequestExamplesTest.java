package academy.restassured.lesson01;

import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Lesson rest-assured/01-first-request: worked example and bad and good example.
 * Lesson text: courses/api-rest-assured/lessons/01-first-request.md
 */
class FirstRequestExamplesTest {

    @Test
    @Lesson("rest-assured/01-first-request/example-1")
    void existingBookReturns200(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/1")
        .then()
            .statusCode(200);
    }

    /** BAD: a Response object exists for every answer, including a 500, so this can never fail. */
    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("rest-assured/01-first-request/bad-and-good-example-1")
    void bad_responseIsNotNull(RequestSpecification systemUnderTest) {
        Response response = given().spec(systemUnderTest).when().get("/books/1");
        assertNotNull(response);
    }

    /** GOOD: states what the specification promises for an existing book. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/bad-and-good-example-1")
    void good_okAndJson(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/1")
        .then()
            .statusCode(200)
            .contentType(ContentType.JSON);
    }
}
