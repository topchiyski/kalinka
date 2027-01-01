package academy.restassured.lesson05;

import academy.restassured.support.NewBook;
import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

/**
 * Lesson rest-assured/05-negative-and-boundary-tests: worked example and bad and good example.
 * Lesson text: courses/api-rest-assured/lessons/05-negative-and-boundary-tests.md
 */
class BoundaryExamplesTest {

    @Test
    @Lesson("rest-assured/05-negative-and-boundary-tests/example-1")
    void missingTitleIsRejected(RequestSpecification systemUnderTest) {
        Map<String, Object> noTitle = Map.of(
                "author", "Iva Petkova",
                "isbn", "9781111111113",
                "price", 10.00,
                "stock", 1);

        given()
            .spec(systemUnderTest)
            .body(noTitle)
        .when()
            .post("/books")
        .then()
            .statusCode(400)
            .body("error", equalTo("VALIDATION_FAILED"))
            .body("fields.field", hasItem("title"));
    }

    /** BAD: one invalid value far from any boundary. A broken comparison passes it too. */
    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1")
    void bad_oneNegativePrice(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
            .body(NewBook.valid().withPrice(new BigDecimal("-5")))
        .when()
            .post("/books")
        .then()
            .statusCode(400);
    }

    /** GOOD: the last valid and first invalid value on each side of the price range. */
    @ParameterizedTest(name = "price {0} -> {1}")
    @CsvSource({ "0.00, 400", "0.01, 201", "9999.99, 201", "10000.00, 400" })
    @GradedAgainstBugs
    @Lesson("rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1")
    void good_priceBoundaries(BigDecimal price, int expectedStatus, RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
            .body(NewBook.valid().withPrice(price))
        .when()
            .post("/books")
        .then()
            .statusCode(expectedStatus);
    }
}
