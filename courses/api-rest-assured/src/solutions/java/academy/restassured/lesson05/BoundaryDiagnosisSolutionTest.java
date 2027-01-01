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
 * Reference repair for rest-assured/05-negative-and-boundary-tests/red-test-1. Explanation:
 * courses/api-rest-assured/solutions/05-negative-and-boundary-tests.md
 */
class BoundaryDiagnosisSolutionTest {

    static Stream<Arguments> titles() {
        return Stream.of(
                arguments("empty", "", 400, hasItem("title")),
                arguments("one character", "A", 201, nullValue()),
                arguments("120 characters wrapped in spaces", " " + "A".repeat(120) + " ", 201, nullValue()),
                arguments("121 characters", "A".repeat(121), 400, hasItem("title")),
                arguments("spaces only", "   ", 400, hasItem("title")));
    }

    @ParameterizedTest(name = "{0} -> {2}")
    @MethodSource("titles")
    @GradedAgainstBugs(of = "rest-assured/05-negative-and-boundary-tests/exercise-1")
    @Lesson("rest-assured/05-negative-and-boundary-tests/red-test-1")
    void titleLengthRule(String label, String title, int expectedStatus, Matcher<?> errorFields,
                         RequestSpecification systemUnderTest) {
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
