package academy.restassured.content.probes;

import academy.junit.Anonymous;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

/** A delete without a token is unauthenticated. */
@ProbeFor("lesson-07-bad-and-good-example-anonymous-can-delete")
class Lesson07BadAndGoodExampleAnonymousCanDeleteProbe {

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/bad-and-good-example-1")
    void underTheBookOneBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/exercise-1")
    void underTheMissingBookBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/02-response-bodies/bad-and-good-example-1")
    void underTheBodyPairBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/02-response-bodies/exercise-1")
    void underTheBodyExerciseBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/03-collections-and-pagination/bad-and-good-example-1")
    void underTheFilterPairBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/03-collections-and-pagination/exercise-1")
    void underThePagingBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/04-creating-resources/bad-and-good-example-1")
    void underTheCreatePairBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/04-creating-resources/exercise-1")
    void underTheCreateExerciseBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1")
    void underTheBoundaryPairBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/05-negative-and-boundary-tests/exercise-1")
    void underTheBoundaryExerciseBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1")
    void underTheDeletePairBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/06-updates-deletes-and-isolation/exercise-1")
    void underTheUpdateExerciseBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/07-authentication-and-authorization/bad-and-good-example-1")
    void underTheAuthorizationPairBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/07-authentication-and-authorization/exercise-1")
    void underTheAuthorizationExerciseBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1")
    void underTheSchemaPairBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-1")
    void underTheSchemaExerciseBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-2")
    void underThePricingBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-3")
    void underTheStockBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-4")
    void underTheOrderAccessBugs(@Anonymous RequestSpecification anonymous) {
        aDeleteWithoutATokenIsUnauthenticated(anonymous);
    }

    private static void aDeleteWithoutATokenIsUnauthenticated(RequestSpecification anonymous) {
        given().spec(anonymous).when().delete("/books/2").then().statusCode(401);
    }
}
