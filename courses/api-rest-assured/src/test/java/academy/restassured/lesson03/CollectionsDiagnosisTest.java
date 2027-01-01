package academy.restassured.lesson03;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * Lesson rest-assured/03-collections-and-pagination, red test 1: a test someone else wrote, and it is red.
 * This item counts for nothing; the run checks your repair against the exercise's bugs only so that you get a true
 * answer.
 * Lesson text: courses/api-rest-assured/lessons/03-collections-and-pagination.md#red-test
 */
class CollectionsDiagnosisTest {

    /**
     * Requirement: GET /books?page=4&size=7 returns the last page of the 25 seed books.
     * The page is exactly as courses/api-rest-assured/shelf/shelf-api.md#books defines a page of books.
     */
    @Test
    @GradedAgainstBugs(of = "rest-assured/03-collections-and-pagination/exercise-1")
    @Lesson("rest-assured/03-collections-and-pagination/red-test-1")
    void lastPageWithSizeSeven(RequestSpecification systemUnderTest) {
        // DIAGNOSIS:

        given()
            .spec(systemUnderTest)
            .queryParam("page", 4)
            .queryParam("size", 7)
        .when()
            .get("/books")
        .then()
            .statusCode(200)
            .body("items.size()", equalTo(7))
            .body("page", equalTo(4))
            .body("size", equalTo(7))
            .body("total", equalTo(25))
            .body("totalPages", equalTo(4));
    }
}
