package academy.restassured.content.fixtures;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/** A scaffold whose failure message does not say which exercise to write. */
class WrongMessageScaffold {

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/exercise-1")
    void scaffold(RequestSpecification systemUnderTest) {
        fail("Not written yet");
    }
}
