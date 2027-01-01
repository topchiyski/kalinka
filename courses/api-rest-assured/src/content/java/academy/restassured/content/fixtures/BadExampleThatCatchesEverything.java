package academy.restassured.content.fixtures;

import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

/** A bad example that is in fact good: it catches every planted bug of its pair, so it shows nothing. */
class BadExampleThatCatchesEverything {

    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("rest-assured/01-first-request/bad-and-good-example-1")
    void bad(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/1")
        .then()
            .statusCode(200)
            .contentType(ContentType.JSON);
    }
}
