package academy.restassured.content.probes;

import academy.junit.Anonymous;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import static academy.restassured.content.probes.ProbeOrders.line;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.not;

/** A reader who reads the admin's order is never told 403, which would say the order exists. */
@ProbeFor("lesson-08-hidden-bug-11")
class Lesson08HiddenBug11Probe {

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/bad-and-good-example-1")
    void underTheBookOneBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/01-first-request/exercise-1")
    void underTheMissingBookBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/02-response-bodies/bad-and-good-example-1")
    void underTheBodyPairBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/02-response-bodies/exercise-1")
    void underTheBodyExerciseBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/03-collections-and-pagination/bad-and-good-example-1")
    void underTheFilterPairBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/03-collections-and-pagination/exercise-1")
    void underThePagingBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/04-creating-resources/bad-and-good-example-1")
    void underTheCreatePairBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/04-creating-resources/exercise-1")
    void underTheCreateExerciseBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/05-negative-and-boundary-tests/bad-and-good-example-1")
    void underTheBoundaryPairBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/05-negative-and-boundary-tests/exercise-1")
    void underTheBoundaryExerciseBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/06-updates-deletes-and-isolation/bad-and-good-example-1")
    void underTheDeletePairBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/06-updates-deletes-and-isolation/exercise-1")
    void underTheUpdateExerciseBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/07-authentication-and-authorization/bad-and-good-example-1")
    void underTheAuthorizationPairBugs(RequestSpecification systemUnderTest,
                                       @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/07-authentication-and-authorization/exercise-1")
    void underTheAuthorizationExerciseBugs(RequestSpecification systemUnderTest,
                                           @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/bad-and-good-example-1")
    void underTheSchemaPairBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-1")
    void underTheSchemaExerciseBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-2")
    void underThePricingBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-3")
    void underTheStockBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/exercise-4")
    void underTheOrderAccessBugs(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        anotherUsersOrderIsNotForbidden(systemUnderTest, anonymous);
    }

    private static void anotherUsersOrderIsNotForbidden(RequestSpecification systemUnderTest,
                                                        RequestSpecification anonymous) {
        String location = ProbeOrders.place(systemUnderTest, line(4, 1)).then().statusCode(201).extract().header("Location");

        given().spec(anonymous).header("Authorization", ProbeUsers.reader(anonymous))
            .when().get(location)
            .then().statusCode(not(403));
    }
}
