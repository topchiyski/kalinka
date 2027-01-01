package academy.restassured.lesson07;

import academy.restassured.support.NewBook;
import academy.junit.Anonymous;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static academy.restassured.support.Shelf.tokenFor;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * Reference repair for rest-assured/07-authentication-and-authorization/red-test-1. Explanation:
 * courses/api-rest-assured/solutions/07-authentication-and-authorization.md
 */
class AuthDiagnosisSolutionTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "anonymous,     401, UNAUTHENTICATED",
            "invalid-token, 401, UNAUTHENTICATED",
            "reader,        403, FORBIDDEN",
            "admin,         201,"
    })
    @GradedAgainstBugs(of = "rest-assured/07-authentication-and-authorization/exercise-1")
    @Lesson("rest-assured/07-authentication-and-authorization/red-test-1")
    void onlyAnAdminMayCreateABook(String caller, int expectedStatus, String expectedError,
                                   @Anonymous RequestSpecification anonymous) {
        RequestSpecification request = given().spec(anonymous).body(NewBook.valid());

        switch (caller) {
            case "anonymous" -> { /* no header at all */ }
            case "invalid-token" -> request.header("Authorization", "Bearer not-a-real-token");
            default -> request.header("Authorization", "Bearer " + tokenFor(anonymous, caller));
        }

        request
        .when()
            .post("/books")
        .then()
            .statusCode(expectedStatus)
            .body("error", equalTo(expectedError));
    }
}
