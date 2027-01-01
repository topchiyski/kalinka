package academy.restassured.lesson07;

import academy.restassured.support.NewBook;
import academy.junit.Anonymous;
import academy.junit.BadExample;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static academy.restassured.support.Shelf.createBook;
import static academy.restassured.support.Shelf.tokenFor;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * Lesson rest-assured/07-authentication-and-authorization: worked example and bad and good example.
 * Lesson text: courses/api-rest-assured/lessons/07-authentication-and-authorization.md
 */
class AuthExamplesTest {

    @Test
    @Lesson("rest-assured/07-authentication-and-authorization/example-1")
    void readerSignsInAndListsOwnOrders(@Anonymous RequestSpecification anonymous) {
        String token =
            given()
                .spec(anonymous)
                .body(Map.of("username", "reader", "password", "reader-pass"))
            .when()
                .post("/auth/token")
            .then()
                .statusCode(200)
                .body("role", equalTo("READER"))
                .extract().path("token");

        given()
            .spec(anonymous)
            .header("Authorization", "Bearer " + token)
        .when()
            .get("/orders")
        .then()
            .statusCode(200);
    }

    /** BAD: only the caller who is supposed to succeed. Green when nobody checks roles. */
    @Test
    @GradedAgainstBugs
    @BadExample
    @Lesson("rest-assured/07-authentication-and-authorization/bad-and-good-example-1")
    void bad_adminCanDelete(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        String location = createBook(systemUnderTest, NewBook.valid());
        String adminToken = tokenFor(anonymous, "admin");

        given().spec(anonymous).header("Authorization", "Bearer " + adminToken)
            .when().delete(location).then().statusCode(204);
    }

    /** GOOD: anonymous and reader are refused first, then the admin succeeds. */
    @Test
    @GradedAgainstBugs
    @Lesson("rest-assured/07-authentication-and-authorization/bad-and-good-example-1")
    void good_onlyAdminCanDelete(RequestSpecification systemUnderTest, @Anonymous RequestSpecification anonymous) {
        String location = createBook(systemUnderTest, NewBook.valid());
        String readerToken = tokenFor(anonymous, "reader");
        String adminToken = tokenFor(anonymous, "admin");

        given().spec(anonymous)
            .when().delete(location).then().statusCode(401);
        given().spec(anonymous).header("Authorization", "Bearer " + readerToken)
            .when().delete(location).then().statusCode(403);
        given().spec(anonymous).header("Authorization", "Bearer " + adminToken)
            .when().delete(location).then().statusCode(204);
    }
}
