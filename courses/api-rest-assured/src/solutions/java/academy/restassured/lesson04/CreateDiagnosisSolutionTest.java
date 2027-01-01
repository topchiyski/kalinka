package academy.restassured.lesson04;

import academy.restassured.support.NewBook;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.RestAssured;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static io.restassured.RestAssured.given;
import static io.restassured.config.JsonConfig.jsonConfig;
import static io.restassured.path.json.config.JsonPathConfig.NumberReturnType.BIG_DECIMAL;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.equalTo;

/**
 * Reference repair for rest-assured/04-creating-resources/red-test-1. Explanation:
 * courses/api-rest-assured/solutions/04-creating-resources.md
 */
class CreateDiagnosisSolutionTest {

    @Test
    @GradedAgainstBugs(of = "rest-assured/04-creating-resources/exercise-1")
    @Lesson("rest-assured/04-creating-resources/red-test-1")
    void createdBookIsStoredAsSent(RequestSpecification systemUnderTest) {
        NewBook book = new NewBook("A Field Guide to Red Builds", "Iva Petkova", "9781111111115",
                new BigDecimal("12.99"), 2, List.of());

        String location =
            given()
                .spec(systemUnderTest)
                .body(book)
            .when()
                .post("/books")
            .then()
                .statusCode(201)
                .extract().header("Location");

        given()
            .spec(systemUnderTest)
            .config(RestAssured.config().jsonConfig(jsonConfig().numberReturnType(BIG_DECIMAL)))
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("title", equalTo(book.title()))
            .body("isbn", equalTo(book.isbn()))
            .body("price", comparesEqualTo(book.price()));
    }
}
