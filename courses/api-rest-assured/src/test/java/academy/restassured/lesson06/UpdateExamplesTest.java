package academy.restassured.lesson06;

import academy.restassured.support.NewBook;
import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static academy.restassured.support.Shelf.bigDecimals;
import static academy.restassured.support.Shelf.createBook;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.equalTo;

/**
 * Lesson rest-assured/06-updates-deletes-and-isolation: worked example and bad and good example.
 * Lesson text: courses/api-rest-assured/lessons/06-updates-deletes-and-isolation.md
 */
class UpdateExamplesTest {

    @Test
    @Lesson("rest-assured/06-updates-deletes-and-isolation/example-1")
    void patchPriceKeepsTitle(RequestSpecification systemUnderTest) {
        String location = createBook(systemUnderTest, NewBook.valid());

        given()
            .spec(systemUnderTest)
            .body(Map.of("price", new BigDecimal("19.50")))
        .when()
            .patch(location)
        .then()
            .statusCode(200);

        given()
            .spec(systemUnderTest)
            .config(bigDecimals())
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("price", comparesEqualTo(new BigDecimal("19.50")))
            .body("title", equalTo(NewBook.valid().title()));
    }

    /** BAD: proves the server agreed, not that the book is gone. */
    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1")
    void bad_deleteReturns204(RequestSpecification systemUnderTest) {
        String location = createBook(systemUnderTest, NewBook.valid());

        given().spec(systemUnderTest).when().delete(location).then().statusCode(204);
    }

    /** GOOD: the book I created is gone. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1")
    void good_deletedBookIsGone(RequestSpecification systemUnderTest) {
        String location = createBook(systemUnderTest, NewBook.valid());

        given().spec(systemUnderTest).when().delete(location).then().statusCode(204);
        given().spec(systemUnderTest).when().get(location).then().statusCode(404);
    }
}
