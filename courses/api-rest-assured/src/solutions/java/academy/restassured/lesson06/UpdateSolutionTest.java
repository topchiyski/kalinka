package academy.restassured.lesson06;

import academy.restassured.support.NewBook;
import academy.junit.GradedAgainstBugs;
import academy.junit.Lesson;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static academy.restassured.support.Shelf.bigDecimals;
import static academy.restassured.support.Shelf.createBook;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;

/**
 * Reference solution for rest-assured/06-updates-deletes-and-isolation/exercise-1.
 * Explanation: courses/api-rest-assured/solutions/06-updates-deletes-and-isolation.md
 */
class UpdateSolutionTest {

    @Test
    @GradedAgainstBugs(of = "rest-assured/06-updates-deletes-and-isolation/exercise-1")
    @Lesson("rest-assured/06-updates-deletes-and-isolation/solution-1")
    void patchChangesOnlyTheFieldsItSends(RequestSpecification systemUnderTest) {
        NewBook original = new NewBook("Patch Me Carefully", "Iva Petkova", "9781111111114",
                new BigDecimal("21.40"), 5, List.of("keep-me"));
        String location = createBook(systemUnderTest, original);

        given()
            .spec(systemUnderTest)
            .body(Map.of("stock", 0))
        .when()
            .patch(location)
        .then()
            .statusCode(200)
            .body("stock", equalTo(0));

        given()
            .spec(systemUnderTest)
            .config(bigDecimals())
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("stock", equalTo(0))
            .body("title", equalTo(original.title()))
            .body("author", equalTo(original.author()))
            .body("isbn", equalTo(original.isbn()))
            .body("price", comparesEqualTo(original.price()))
            .body("tags", contains("keep-me"));

        // Sending the tags the book already has changes nothing, however often it is sent.
        given()
            .spec(systemUnderTest)
            .body(Map.of("tags", List.of("keep-me")))
        .when()
            .patch(location)
        .then()
            .statusCode(200);

        given()
            .spec(systemUnderTest)
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("tags", contains("keep-me"));
    }
}
