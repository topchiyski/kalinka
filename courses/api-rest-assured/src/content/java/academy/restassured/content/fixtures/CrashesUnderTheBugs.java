package academy.restassured.content.fixtures;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

/** A solution that throws instead of failing an assertion when the answer is not 404. */
class CrashesUnderTheBugs {

    @Test
    @GradedAgainstBugs(of = "rest-assured/01-first-request/exercise-1")
    @Lesson("rest-assured/01-first-request/solution-1")
    void solution(RequestSpecification systemUnderTest) {
        Response response = given().spec(systemUnderTest).when().get("/books/9999");
        if (response.statusCode() != 404) {
            throw new IllegalStateException("The answer was " + response.statusCode());
        }
    }
}
