package academy.restassured.lesson02;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Lesson rest-assured/02-response-bodies, red test 1: a test someone else wrote, and the run marks it red.
 * This item counts for nothing; the run checks your repair against the exercise's bugs only so that you get a true
 * answer.
 * Lesson text: courses/api-rest-assured/lessons/02-response-bodies.md#red-test
 */
class ResponseBodyDiagnosisTest {

    /**
     * Requirement: GET /books/3 returns book 3 exactly as the seed data says.
     * The fields are title, author, isbn and stock: courses/api-rest-assured/shelf/shelf-api.md#seed-data
     */
    @Test
    @GradedAgainstBugs(of = "rest-assured/02-response-bodies/exercise-1")
    @Lesson("rest-assured/02-response-bodies/red-test-1")
    void bookThreeHasExactValues(RequestSpecification systemUnderTest) {
        // DIAGNOSIS:

        Response response = given().spec(systemUnderTest).when().get("/books/3");
        int stock = response.path("stock");
        String isbn = response.path("isbn");

        assertEquals(200, response.statusCode());
        assertEquals("Boundaries and Other Lies", response.path("title"));
        assertEquals("Petar Kolev", response.path("author"));
        assertEquals(13, isbn.length());
        assertEquals("9780000000003", isbn);
        assertEquals(7, stock);
    }
}
