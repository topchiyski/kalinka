package academy.restassured.content.probes;

import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;

/** The orders a probe places, each line a book of the seed and a quantity. */
final class ProbeOrders {

    private ProbeOrders() {
    }

    static Map<String, Integer> line(int bookId, int quantity) {
        return Map.of("bookId", bookId, "quantity", quantity);
    }

    /** Places an order of these lines as this caller and answers the reply, whatever its status. */
    @SafeVarargs
    static Response place(RequestSpecification caller, Map<String, Integer>... lines) {
        return given().spec(caller).body(Map.of("lines", List.of(lines))).when().post("/orders");
    }
}
