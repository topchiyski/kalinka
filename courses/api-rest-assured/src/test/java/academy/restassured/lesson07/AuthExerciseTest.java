package academy.restassured.lesson07;

import academy.junit.Anonymous;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Lesson rest-assured/07-authentication-and-authorization, exercise 1.
 * Lesson text: courses/api-rest-assured/lessons/07-authentication-and-authorization.md#exercise
 */
class AuthExerciseTest {

    /**
     * Requirement: only an ADMIN may create a book. Every other caller gets the status and "error" value the
     * specification gives. Send POST /books with a valid book, once for each kind of caller.
     * The callers you design go in the rows, one each, with the columns your test needs. Keep one row until
     * you write your own: with no rows at all, JUnit stops with an error before the test runs.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "TODO replace this row"
    })
    @GradedAgainstBugs
    @Lesson("rest-assured/07-authentication-and-authorization/exercise-1")
    void onlyAnAdminMayCreateABook(String caller, @Anonymous RequestSpecification anonymous) {
        // Prediction for lesson 07: think of every kind of caller who could send this request. Name three ways
        // Shelf could let the wrong one in, or turn one away with the wrong answer.
        // Optional: nothing reads these lines, and a guess before the run makes its answer easier to remember.
        // 1.
        // 2.
        // 3.

        // TODO: write the test for the requirement above.
        fail("Not written yet: write the test for lesson 07, exercise 1"
                + " (rest-assured/07-authentication-and-authorization/exercise-1)");
    }
}
