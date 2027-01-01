package academy.restassured.lesson08;

import academy.junit.Anonymous;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static academy.restassured.support.Shelf.bigDecimals;
import static academy.restassured.support.Shelf.signedInAs;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

/**
 * Reference solutions for the final project, rest-assured/08-maintainable-suites-and-final-project/exercise-2 to
 * exercise-4.
 * Explanation: courses/api-rest-assured/solutions/08-maintainable-suites-and-final-project.md
 */
class OrdersFinalProjectSolutionTest {

    /*
     * Pricing table of test cases (prices from the seed data; the first line's unitPrice and lineTotal in every row):
     * | rule                                  | input              | expected result                                |
     * | 3: exactly 50.00 gets the discount    | book 18 x4         | subtotal 50.00, discount 5.00, total 45.00     |
     * | 3: just below 50.00 gets none         | book 4 x5          | subtotal 49.95, discount 0.00, total 49.95     |
     * | 3: 10 % rounded half up               | book 7 x5          | subtotal 55.75, discount 5.58, total 50.17     |
     * | 2: subtotal is the sum of every line  | book 4 x1, 7 x1    | subtotal 21.14, discount 0.00, total 21.14     |
     * | 1: lineTotal = unitPrice x quantity   | book 7 x3          | unitPrice 11.15, lineTotal 33.45, total 33.45  |
     */
    @ParameterizedTest(name = "{0} -> total {5}")
    @CsvSource(delimiter = '|', value = {
            "18x4     | 12.50 | 50.00 | 50.00 | 5.00 | 45.00",
            "4x5      |  9.99 | 49.95 | 49.95 | 0.00 | 49.95",
            "7x5      | 11.15 | 55.75 | 55.75 | 5.58 | 50.17",
            "4x1 7x1  |  9.99 |  9.99 | 21.14 | 0.00 | 21.14",
            "7x3      | 11.15 | 33.45 | 33.45 | 0.00 | 33.45"
    })
    @GradedAgainstBugs(of = "rest-assured/08-maintainable-suites-and-final-project/exercise-2")
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/solution-2")
    void pricing(String basket, BigDecimal unitPrice, BigDecimal lineTotal, BigDecimal subtotal,
                 BigDecimal discount, BigDecimal total, @Anonymous RequestSpecification anonymous) {
        List<Map<String, Integer>> lines = Arrays.stream(basket.trim().split("\\s+"))
                .map(line -> line.split("x"))
                .map(pair -> Map.of("bookId", Integer.parseInt(pair[0]), "quantity", Integer.parseInt(pair[1])))
                .toList();

        given()
            .spec(signedInAs(anonymous, "reader"))
            .config(bigDecimals())
            .body(Map.of("lines", lines))
        .when()
            .post("/orders")
        .then()
            .statusCode(201)
            .body("lines[0].unitPrice", comparesEqualTo(unitPrice))
            .body("lines[0].lineTotal", comparesEqualTo(lineTotal))
            .body("subtotal", comparesEqualTo(subtotal))
            .body("discount", comparesEqualTo(discount))
            .body("total", comparesEqualTo(total));
    }

    /*
     * Stock table of test cases (seed: book 5 stock 1, book 4 stock 100, book 2 stock 3), run in this order:
     * | rule                                           | input                | expected result                      |
     * | 1: an order reduces stock by the quantity      | book 5 x1            | 201, book 5 stock 0                  |
     * | 2: more than the stock is refused              | book 5 x1 again      | 409 OUT_OF_STOCK                     |
     * | 1: reduced by exactly the quantity             | book 4 x3            | 201, book 4 stock 97                 |
     * | 3: reading an order never changes stock        | that order, read x2  | 200 each time, book 4 still 97       |
     * | 2: refused means no stock changes              | book 4 x1, book 2 x4 | 409, book 4 still 97, book 2 still 3 |
     * | two lines on one book: the check uses the sum  | book 2 x2, book 2 x2 | 409 OUT_OF_STOCK, book 2 still 3     |
     */
    @Test
    @GradedAgainstBugs(of = "rest-assured/08-maintainable-suites-and-final-project/exercise-3")
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/solution-3")
    void stock(@Anonymous RequestSpecification anonymous) {
        RequestSpecification reader = signedInAs(anonymous, "reader");

        placeOrder(reader, List.of(line(5, 1))).then().statusCode(201);
        stockOf(anonymous, 5, 0);

        placeOrder(reader, List.of(line(5, 1))).then().statusCode(409).body("error", equalTo("OUT_OF_STOCK"));

        String order = placeOrder(reader, List.of(line(4, 3))).then().statusCode(201).extract().header("Location");
        stockOf(anonymous, 4, 97);

        given().spec(reader).when().get(order).then().statusCode(200);
        given().spec(reader).when().get(order).then().statusCode(200);
        stockOf(anonymous, 4, 97);

        placeOrder(reader, List.of(line(4, 1), line(2, 4))).then().statusCode(409);
        stockOf(anonymous, 4, 97);
        stockOf(anonymous, 2, 3);

        placeOrder(reader, List.of(line(2, 2), line(2, 2)))
                .then().statusCode(409).body("error", equalTo("OUT_OF_STOCK"));
        stockOf(anonymous, 2, 3);
    }

    /*
     * Access table of test cases (one order placed by reader):
     * | rule                                         | input                     | expected result                |
     * | privacy: another user's order does not exist | reader2, GET /orders/{id} | 404 ORDER_NOT_FOUND, never 403 |
     * | GET /orders lists only your own orders       | reader2, GET /orders      | 200, without the order         |
     * | GET /orders needs a signed-in user           | no token, GET /orders     | 401                            |
     * | the owner may read the order                 | reader, GET /orders/{id}  | 200, owner reader              |
     * | an ADMIN may read any order                  | admin, GET /orders/{id}   | 200, owner reader              |
     * | POST /orders needs a signed-in user          | no token, POST /orders    | 401 UNAUTHENTICATED            |
     * | an order id with no order                    | reader, GET /orders/999   | 404 ORDER_NOT_FOUND            |
     */
    @Test
    @GradedAgainstBugs(of = "rest-assured/08-maintainable-suites-and-final-project/exercise-4")
    @Lesson("rest-assured/08-maintainable-suites-and-final-project/solution-4")
    void access(@Anonymous RequestSpecification anonymous) {
        RequestSpecification reader = signedInAs(anonymous, "reader");
        RequestSpecification reader2 = signedInAs(anonymous, "reader2");

        var created = placeOrder(reader, List.of(line(4, 1))).then().statusCode(201).extract();
        String location = created.header("Location");
        int orderId = created.path("id");

        given().spec(reader2).when().get(location)
            .then().statusCode(404).body("error", equalTo("ORDER_NOT_FOUND"));

        given().spec(reader2).when().get("/orders")
            .then().statusCode(200).body("id", not(hasItem(orderId)));

        given().spec(anonymous).when().get("/orders")
            .then().statusCode(401);

        given().spec(reader).when().get(location)
            .then().statusCode(200).body("owner", equalTo("reader"));

        given().spec(signedInAs(anonymous, "admin")).when().get(location)
            .then().statusCode(200).body("owner", equalTo("reader"));

        given().spec(anonymous).body(Map.of("lines", List.of(line(4, 1)))).when().post("/orders")
            .then().statusCode(401).body("error", equalTo("UNAUTHENTICATED"));

        given().spec(reader).when().get("/orders/999")
            .then().statusCode(404).body("error", equalTo("ORDER_NOT_FOUND"));
    }

    private static Map<String, Integer> line(int bookId, int quantity) {
        return Map.of("bookId", bookId, "quantity", quantity);
    }

    private static Response placeOrder(RequestSpecification customer, List<Map<String, Integer>> lines) {
        return given().spec(customer).body(Map.of("lines", lines)).when().post("/orders");
    }

    private static void stockOf(RequestSpecification anyone, int bookId, int expected) {
        given().spec(anyone).when().get("/books/" + bookId)
            .then().statusCode(200).body("stock", equalTo(expected));
    }
}
