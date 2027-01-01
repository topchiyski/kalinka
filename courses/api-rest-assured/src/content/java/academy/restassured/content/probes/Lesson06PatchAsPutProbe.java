package academy.restassured.content.probes;

import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/** A patch of the stock keeps the title. */
@ProbeFor("lesson-06-patch-as-put")
class Lesson06PatchAsPutProbe {

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/bad-and-good-example-1")
    void underTheBookOneBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/exercise-1")
    void underTheMissingBookBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/02-response-bodies/bad-and-good-example-1")
    void underTheBodyPairBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/02-response-bodies/exercise-1")
    void underTheBodyExerciseBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/03-collections-and-pagination/bad-and-good-example-1")
    void underTheFilterPairBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/03-collections-and-pagination/exercise-1")
    void underThePagingBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/04-creating-resources/bad-and-good-example-1")
    void underTheCreatePairBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/04-creating-resources/exercise-1")
    void underTheCreateExerciseBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1")
    void underTheBoundaryPairBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/05-negative-and-boundary-tests/exercise-1")
    void underTheBoundaryExerciseBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1")
    void underTheDeletePairBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/06-updates-deletes-and-isolation/exercise-1")
    void underTheUpdateExerciseBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/07-authentication-and-authorization/bad-and-good-example-1")
    void underTheAuthorizationPairBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/07-authentication-and-authorization/exercise-1")
    void underTheAuthorizationExerciseBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1")
    void underTheSchemaPairBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-1")
    void underTheSchemaExerciseBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-2")
    void underThePricingBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-3")
    void underTheStockBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-4")
    void underTheOrderAccessBugs(RequestSpecification systemUnderTest) {
        aPatchKeepsTheTitle(systemUnderTest);
    }

    private static void aPatchKeepsTheTitle(RequestSpecification systemUnderTest) {
        int id = ProbeBooks.create(systemUnderTest);
        given().spec(systemUnderTest).body(Map.of("stock", 3)).when().patch("/books/{id}", id);

        given().spec(systemUnderTest).when().get("/books/{id}", id).then().body("title", equalTo(ProbeBooks.TITLE));
    }
}
