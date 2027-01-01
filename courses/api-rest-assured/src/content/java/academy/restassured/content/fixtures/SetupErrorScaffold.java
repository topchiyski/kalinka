package academy.restassured.content.fixtures;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/** A scaffold whose setup breaks, so its own fail(...) is never reached. */
class SetupErrorScaffold {

    @BeforeEach
    void setUp() {
        throw new IllegalStateException("The fixture's setup breaks on purpose.");
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/exercise-1")
    void scaffold(RequestSpecification systemUnderTest) {
        fail("Not written yet: write the test for lesson 01, exercise 1 (rest-assured/01-first-request/exercise-1)");
    }
}
