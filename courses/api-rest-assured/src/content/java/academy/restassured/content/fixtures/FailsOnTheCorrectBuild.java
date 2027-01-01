package academy.restassured.content.fixtures;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

/** A solution that expects 200 for a book that does not exist, so it fails on the bug-free Shelf. */
class FailsOnTheCorrectBuild {

    @Test
    @GradedAgainstBugs(of = "rest-assured/01-first-request/exercise-1")
    @Lesson("rest-assured/01-first-request/solution-1")
    void solution(RequestSpecification systemUnderTest) {
        given()
            .spec(systemUnderTest)
        .when()
            .get("/books/9999")
        .then()
            .statusCode(200);
    }
}
