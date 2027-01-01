package academy.restassured.support;

import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.RestAssuredConfig;
import io.restassured.specification.RequestSpecification;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static io.restassured.config.JsonConfig.jsonConfig;
import static io.restassured.path.json.config.JsonPathConfig.NumberReturnType.BIG_DECIMAL;

/**
 * Small helpers that grow with the course. Each one asserts its own step, so a broken
 * arrange step fails loudly where it happens instead of confusing a later assertion.
 *
 * <ul>
 *   <li>{@link #createBook}: lesson rest-assured/06-updates-deletes-and-isolation (arrange through the API)</li>
 *   <li>{@link #tokenFor}: lesson rest-assured/07-authentication-and-authorization (signing in)</li>
 *   <li>{@link #signedInAs}: lesson rest-assured/08-maintainable-suites-and-final-project (composing
 *       specifications)</li>
 *   <li>{@link #bigDecimals}: lesson rest-assured/02-response-bodies (money as BigDecimal)</li>
 * </ul>
 */
public final class Shelf {

    private Shelf() {
    }

    /** Creates a book and returns its absolute URL from the Location header. */
    public static String createBook(RequestSpecification systemUnderTest, NewBook book) {
        return given()
                .spec(systemUnderTest)
                .body(book)
            .when()
                .post("/books")
            .then()
                .statusCode(201)
                .extract().header("Location");
    }

    /** Signs in one of the Shelf users (reader, reader2, admin) and returns the bearer token. */
    public static String tokenFor(RequestSpecification anonymous, String username) {
        return given()
                .spec(anonymous)
                .body(Map.of("username", username, "password", username + "-pass"))
            .when()
                .post("/auth/token")
            .then()
                .statusCode(200)
                .extract().path("token");
    }

    /** The anonymous spec plus a bearer token for the given user. */
    public static RequestSpecification signedInAs(RequestSpecification anonymous, String username) {
        return new RequestSpecBuilder()
                .addRequestSpecification(anonymous)
                .addHeader("Authorization", "Bearer " + tokenFor(anonymous, username))
                .build();
    }

    /** REST Assured config that reads JSON decimals as BigDecimal. */
    public static RestAssuredConfig bigDecimals() {
        return RestAssured.config().jsonConfig(jsonConfig().numberReturnType(BIG_DECIMAL));
    }
}
