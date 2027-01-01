package academy.restassured.lesson08;

import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import io.restassured.specification.ResponseSpecification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Lesson rest-assured/08-maintainable-suites-and-final-project: worked examples and bad and good example.
 * Lesson text: courses/api-rest-assured/lessons/08-maintainable-suites-and-final-project.md
 */
class MaintainableExamplesTest {

    static final ResponseSpecification OK_JSON = new ResponseSpecBuilder()
            .expectStatusCode(200)
            .expectContentType(ContentType.JSON)
            .build();

    @Test
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/example-1")
    void bookOneAsRecord(RequestSpecification systemUnderTest) {
        Book book =
            given()
                .spec(systemUnderTest)
                .log().ifValidationFails()
            .when()
                .get("/books/1")
            .then()
                .log().ifValidationFails()
                .spec(OK_JSON)
                .extract().as(Book.class);

        assertEquals(new Book(1, "Testing in the Dark", "Mira Ivanova", "9780000000001",
                new BigDecimal("24.50"), 12, List.of("testing", "craft")), book);
    }

    @Test
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/example-2")
    void bookOneMatchesSchema(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/1")
        .then()
            .spec(OK_JSON)
            .body(matchesJsonSchemaInClasspath("schemas/book.schema.json"));
    }

    /** BAD: two values and nothing about structure. Green when price changes type or id disappears. */
    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1")
    void bad_twoValues(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/1")
        .then()
            .spec(OK_JSON)
            .body("title", equalTo("Testing in the Dark"))
            .body("author", equalTo("Mira Ivanova"));
    }

    /** GOOD: the whole structural contract of the object. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1")
    void good_schema(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/1")
        .then()
            .spec(OK_JSON)
            .body(matchesJsonSchemaInClasspath("schemas/book.schema.json"));
    }
}
