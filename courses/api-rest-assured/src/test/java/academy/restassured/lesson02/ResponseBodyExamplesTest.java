package academy.restassured.lesson02;

import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.RestAssured;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static io.restassured.RestAssured.given;
import static io.restassured.config.JsonConfig.jsonConfig;
import static io.restassured.path.json.config.JsonPathConfig.NumberReturnType.BIG_DECIMAL;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Lesson rest-assured/02-response-bodies: worked examples and bad and good example.
 * Lesson text: courses/api-rest-assured/lessons/02-response-bodies.md
 */
class ResponseBodyExamplesTest {

    @Test
    @Lesson("rest-assured/02-response-bodies/example-1")
    void bookOneHasItsValues(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/1")
        .then()
            .statusCode(200)
            .body("title", equalTo("Testing in the Dark"))
            .body("author", equalTo("Mira Ivanova"))
            .body("stock", equalTo(12))
            .body("tags", hasItems("testing", "craft"));
    }

    @Test
    @Lesson("rest-assured/02-response-bodies/example-2")
    void bookOnePriceAsBigDecimal(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
            .config(RestAssured.config().jsonConfig(jsonConfig().numberReturnType(BIG_DECIMAL)))
        .when()
            .get("/books/1")
        .then()
            .statusCode(200)
            .body("price", comparesEqualTo(new BigDecimal("24.50")));
    }

    /** BAD: presence checks. Green for a wrong title and for an empty author. */
    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("rest-assured/02-response-bodies/bad-and-good-example-1")
    void bad_fieldsArePresent(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/3")
        .then()
            .statusCode(200)
            .body("title", notNullValue())
            .body("author", notNullValue());
    }

    /** GOOD: value checks taken from the seed data. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/02-response-bodies/bad-and-good-example-1")
    void good_fieldsHaveTheirValues(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/3")
        .then()
            .statusCode(200)
            .body("title", equalTo("Boundaries and Other Lies"))
            .body("author", equalTo("Petar Kolev"));
    }
}
