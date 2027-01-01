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
 * Lesson rest-assured/07-authentication-and-authorization, red test 1: a test someone else wrote, and it is
 * red. This item counts for nothing; the run checks your repair against the exercise's bugs only so that you get a
 * true answer.
 * Lesson text: courses/api-rest-assured/lessons/07-authentication-and-authorization.md#red-test
 */
class AuthDiagnosisTest {

    /**
     * Requirement: only an ADMIN may create a book. No token, or a token the service did not issue, gets
     * 401 UNAUTHENTICATED. A READER gets 403 FORBIDDEN.
     * Source: courses/api-rest-assured/shelf/shelf-api.md#authentication
     */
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
        // DIAGNOSIS:

        RequestSpecification request = given().spec(anonymous).body(NewBook.valid());

        switch (caller) {
            case "anonymous" -> { /* no header at all */ }
            case "invalid-token" -> request.header("Authorization", "Bearer not-a-real-token");
            case "reader" -> request.header("Authorization", tokenFor(anonymous, caller));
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
