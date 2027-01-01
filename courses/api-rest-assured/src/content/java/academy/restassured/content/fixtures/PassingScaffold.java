package academy.restassured.content.fixtures;

import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

/** A scaffold that passes as shipped, so it guides no learner to write anything. */
class PassingScaffold {

    @Test
    @Lesson("rest-assured/01-first-request/exercise-1")
    void scaffold(RequestSpecification systemUnderTest) {
        // Empty on purpose: a scaffold that asks for nothing passes.
    }
}
