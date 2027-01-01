package academy.restassured.lesson04;

import academy.restassured.support.NewBook;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * Lesson rest-assured/04-creating-resources, red test 1: a test someone else wrote, and it is red. This
 * item counts for nothing; the run checks your repair against the exercise's bugs only so that you get a true
 * answer.
 * Lesson text: courses/api-rest-assured/lessons/04-creating-resources.md#red-test
 */
class CreateDiagnosisTest {

    /**
     * Requirement: POST /books with a valid book stores the book as sent, and answers as
     * courses/api-rest-assured/shelf/shelf-api.md#books says for a create.
     */
    @Test
    @GradedAgainstBugs(of = "rest-assured/04-creating-resources/exercise-1")
    @Lesson("rest-assured/04-creating-resources/red-test-1")
    void createdBookIsStoredAsSent(RequestSpecification systemUnderTest) {
        // DIAGNOSIS: replace this with one line: what is wrong, and where.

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
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("title", equalTo(book.title()))
            .body("isbn", equalTo(book.isbn()))
            .body("price", equalTo(12.99));
    }
}
