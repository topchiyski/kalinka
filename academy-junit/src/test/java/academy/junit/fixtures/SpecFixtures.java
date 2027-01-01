package academy.junit.fixtures;

import academy.junit.AcademyExtension;
import academy.junit.Anonymous;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static io.restassured.RestAssured.given;

/** Tests that ask for the specs, run through a nested Launcher. */
public final class SpecFixtures {

    private SpecFixtures() {
    }

    /** Only asks for the systemUnderTest spec, for the loopback rule. */
    public static class NeedsSpec {
        @Test
        @ExtendWith(AcademyExtension.class)
        void needsSpec(RequestSpecification systemUnderTest) {
            // resolving the parameter is the test
        }
    }

    /** A lesson test that sends one request with the anonymous spec (FUNCTIONAL-REQUIREMENT-12). */
    public static class AnonymousInALesson {
        @Test
        @Lesson("rest-assured/01-first-request/example-1")
        void readsABookWithoutAToken(@Anonymous RequestSpecification anonymous) {
            given().spec(anonymous).get("/books/1");
        }
    }
}
