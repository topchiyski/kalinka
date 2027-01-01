package academy.restassured.lesson04;

import academy.restassured.support.NewBook;
import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.matchesPattern;

/**
 * Lesson rest-assured/04-creating-resources: worked example and bad and good example.
 * Lesson text: courses/api-rest-assured/lessons/04-creating-resources.md
 */
class CreateExamplesTest {

    private static final NewBook BOOK = new NewBook("Test Doubles at Work", "Iva Petkova", "9781111111111",
            new BigDecimal("15.00"), 4, List.of("automation"));

    @Test
    @Lesson("rest-assured/04-creating-resources/example-1")
    void createAndReadBack(RequestSpecification systemUnderTest) {
        String location =
            given()
                .spec(systemUnderTest)
                .body(BOOK)
            .when()
                .post("/books")
            .then()
                .statusCode(201)
                .header("Location", matchesPattern(".*/shelf/books/\\d+"))
                .extract().header("Location");

        given()
            .spec(systemUnderTest)
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("title", equalTo(BOOK.title()))
            .body("tags", contains("automation"));
    }

    /** BAD: trusts the 201 reply. Green when nothing is stored. */
    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("rest-assured/04-creating-resources/bad-and-good-example-1")
    void bad_trustsTheReply(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
            .body(BOOK)
        .when()
            .post("/books")
        .then()
            .statusCode(201);
    }

    /** GOOD: reads the book back from Location and checks what was stored. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/04-creating-resources/bad-and-good-example-1")
    void good_readsTheDataBack(RequestSpecification systemUnderTest) {
        String location =
            given().spec(systemUnderTest).body(BOOK)
            .when().post("/books")
            .then().statusCode(201).extract().header("Location");

        given()
            .spec(systemUnderTest)
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("tags", contains("automation"));
    }
}
