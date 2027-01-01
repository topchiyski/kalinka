package academy.restassured.lesson03;

import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.not;

/**
 * Lesson rest-assured/03-collections-and-pagination: worked example and bad and good example.
 * Lesson text: courses/api-rest-assured/lessons/03-collections-and-pagination.md
 */
class CollectionsExamplesTest {

    @Test
    @Lesson("rest-assured/03-collections-and-pagination/example-1")
    void filterByAuthor(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
            .queryParam("author", "Mira Ivanova")
        .when()
            .get("/books")
        .then()
            .statusCode(200)
            .body("items.author", everyItem(equalTo("Mira Ivanova")))
            .body("items.id", contains(1, 6, 11, 16))
            .body("total", equalTo(4));
    }

    /** BAD: green for an ignored filter and for a lost match. */
    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("rest-assured/03-collections-and-pagination/bad-and-good-example-1")
    void bad_somethingCameBack(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
            .queryParam("author", "Mira Ivanova")
        .when()
            .get("/books")
        .then()
            .statusCode(200)
            .body("items", not(empty()));
    }

    /** GOOD: only matching books, and all of them. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/03-collections-and-pagination/bad-and-good-example-1")
    void good_onlyAndAllMatches(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
            .queryParam("author", "Mira Ivanova")
        .when()
            .get("/books")
        .then()
            .statusCode(200)
            .body("items.author", everyItem(equalTo("Mira Ivanova")))
            .body("items.id", contains(1, 6, 11, 16))
            .body("total", equalTo(4));
    }
}
