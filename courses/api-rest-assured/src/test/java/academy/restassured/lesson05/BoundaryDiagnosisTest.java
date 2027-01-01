package academy.restassured.lesson05;

import academy.restassured.support.NewBook;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.hamcrest.Matcher;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * Lesson rest-assured/05-negative-and-boundary-tests, red test 1: a test someone else wrote, and it is red.
 * This item counts for nothing; the run checks your repair against the exercise's bugs only so that you get a true
 * answer.
 * Lesson text: courses/api-rest-assured/lessons/05-negative-and-boundary-tests.md#red-test
 */
class BoundaryDiagnosisTest {

    static Stream<Arguments> titles() {
        return Stream.of(
                arguments("empty", "", 400, hasItem("title")),
                arguments("one character", "A", 201, nullValue()),
                arguments("120 characters wrapped in spaces", " " + "A".repeat(120) + " ", 400, hasItem("title")),
                arguments("121 characters", "A".repeat(121), 400, hasItem("title")),
                arguments("spaces only", "   ", 400, hasItem("title")));
    }

    /**
     * Requirement: title is required and must be 1 to 120 characters after trimming spaces. Whitespace only
     * is invalid. A rejected POST /books answers 400 VALIDATION_FAILED and names the field.
     * Source: courses/api-rest-assured/shelf/shelf-api.md#books
     */
    @ParameterizedTest(name = "{0} -> {2}")
    @MethodSource("titles")
    @GradedAgainstBugs(of = "rest-assured/05-negative-and-boundary-tests/exercise-1")
    @Lesson("rest-assured/05-negative-and-boundary-tests/red-test-1")
    void titleLengthRule(String label, String title, int expectedStatus, Matcher<?> errorFields,
                         RequestSpecification systemUnderTest) {
        // DIAGNOSIS: replace this with one line: what is wrong, and where.

        given()
            .spec(systemUnderTest)
            .body(NewBook.valid().withTitle(title))
        .when()
            .post("/books")
        .then()
            .statusCode(expectedStatus)
            .body("fields.field", errorFields);
    }
}
