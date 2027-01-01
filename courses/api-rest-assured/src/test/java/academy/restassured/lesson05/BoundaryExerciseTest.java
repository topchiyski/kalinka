package academy.restassured.lesson05;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * Lesson rest-assured/05-negative-and-boundary-tests, exercise 1.
 * Lesson text: courses/api-rest-assured/lessons/05-negative-and-boundary-tests.md#exercise
 */
class BoundaryExerciseTest {

    /**
     * The title values you design, one row each, with the columns your test needs. Keep one row until you
     * write your own: with no rows at all, JUnit stops with an error before the test runs.
     */
    static Stream<Arguments> titles() {
        return Stream.of(
                arguments("TODO replace this row", "TODO")
        );
    }

    /**
     * Requirement: title is required and must be 1 to 120 characters after trimming spaces. Whitespace only
     * is invalid. A rejected POST /books answers 400 VALIDATION_FAILED and names the field.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("titles")
    @GradedAgainstBugs
    @Lesson("rest-assured/05-negative-and-boundary-tests/exercise-1")
    void titleLengthRule(String label, String title, RequestSpecification systemUnderTest) {
        // Prediction for lesson 05: name three title values where a developer most likely got this rule wrong.
        // Optional: nothing reads these lines, and a guess before the run makes its answer easier to remember.
        // 1.
        // 2.
        // 3.

        // TODO: write the test for the requirement above.
        fail("Not written yet: write the test for lesson 05, exercise 1"
                + " (rest-assured/05-negative-and-boundary-tests/exercise-1)");
    }
}
