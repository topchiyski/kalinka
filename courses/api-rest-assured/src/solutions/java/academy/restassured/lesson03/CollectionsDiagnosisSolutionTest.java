package academy.restassured.lesson03;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;

/**
 * Reference repair for rest-assured/03-collections-and-pagination/red-test-1. Explanation:
 * courses/api-rest-assured/solutions/03-collections-and-pagination.md
 */
class CollectionsDiagnosisSolutionTest {

    @Test
    @GradedAgainstBugs(of = "rest-assured/03-collections-and-pagination/exercise-1")
    @Lesson("rest-assured/03-collections-and-pagination/red-test-1")
    void lastPageWithSizeSeven(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
            .queryParam("page", 4)
            .queryParam("size", 7)
        .when()
            .get("/books")
        .then()
            .statusCode(200)
            .body("items.id", contains(22, 23, 24, 25))
            .body("page", equalTo(4))
            .body("size", equalTo(7))
            .body("total", equalTo(25))
            .body("totalPages", equalTo(4));
    }
}
