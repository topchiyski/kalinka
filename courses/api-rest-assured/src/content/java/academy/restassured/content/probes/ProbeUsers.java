package academy.restassured.content.probes;

import io.restassured.specification.RequestSpecification;

import java.util.Map;

import static io.restassured.RestAssured.given;

/** The Authorization values a probe sends as a signed-in user who is not the admin. */
final class ProbeUsers {

    private ProbeUsers() {
    }

    /** The Authorization value of a new token for the user {@code reader}. */
    static String reader(RequestSpecification anonymous) {
        String token = given().spec(anonymous).body(Map.of("username", "reader", "password", "reader-pass"))
                .when().post("/auth/token").then().statusCode(200).extract().path("token");
        return "Bearer " + token;
    }
}
