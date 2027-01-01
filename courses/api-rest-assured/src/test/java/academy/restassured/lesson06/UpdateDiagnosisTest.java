package academy.restassured.lesson06;

import academy.restassured.support.NewBook;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static academy.restassured.support.Shelf.bigDecimals;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;

/**
 * Lesson rest-assured/06-updates-deletes-and-isolation, red test 1: a test someone else wrote, and it is
 * red. This item counts for nothing; the run checks your repair against the exercise's bugs only so that you get a
 * true answer.
 * Lesson text: courses/api-rest-assured/lessons/06-updates-deletes-and-isolation.md#red-test
 */
class UpdateDiagnosisTest {

    /**
     * Requirement: a PATCH changes only the fields it sends, and sets each of them to the value sent.
     * Source: courses/api-rest-assured/shelf/shelf-api.md#books
     */
    @Test
    @GradedAgainstBugs(of = "rest-assured/06-updates-deletes-and-isolation/exercise-1")
    @Lesson("rest-assured/06-updates-deletes-and-isolation/red-test-1")
    void patchChangesOnlyTheFieldsItSends(RequestSpecification systemUnderTest) {
        // DIAGNOSIS: replace this with one line: what is wrong, and where.

        // Book 26 is the book the create test before this one made.
        NewBook created = new NewBook("Patch Me Carefully", "Iva Petkova", "9781111111114",
                new BigDecimal("21.40"), 5, List.of("keep-me"));

        given()
            .spec(systemUnderTest)
            .body(Map.of("stock", 0))
        .when()
            .patch("/books/26")
        .then()
            .statusCode(200);

        given()
            .spec(systemUnderTest)
            .config(bigDecimals())
        .when()
            .get("/books/26")
        .then()
            .statusCode(200)
            .body("stock", equalTo(0))
            .body("title", equalTo(created.title()))
            .body("author", equalTo(created.author()))
            .body("isbn", equalTo(created.isbn()))
            .body("price", comparesEqualTo(created.price()))
            .body("tags", contains("keep-me"));

        given()
            .spec(systemUnderTest)
            .body(Map.of("tags", List.of("keep-me")))
        .when()
            .patch("/books/26")
        .then()
            .statusCode(200);

        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/26")
        .then()
            .statusCode(200)
            .body("tags", contains("keep-me"));
    }
}
