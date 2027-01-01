package academy.restassured.content;

import academy.junit.spi.ServerUrl;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.filter.Filter;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * REST Assured maps Java records with the Jackson that the course module has on its test
 * classpath, against the Shelf itself: a record goes out as a JSON body, and a book comes back
 * into a record whole. REST Assured 6.0.1 tries Jackson 3 before Jackson 2, and the course has
 * both.
 */
@ExtendWith(ProofShelf.class)
class RecordMappingTest {

    record Credentials(String username, String password) {
    }

    record ShelfBook(long id, String title, String author, String isbn, BigDecimal price, int stock,
                     List<String> tags) {
    }

    record Stamp(Instant at) {
    }

    @Test
    void aRecordSentAsABodyIsWrittenAsAJsonObject() {
        String role = given().spec(shelf()).contentType(ContentType.JSON)
                .body(new Credentials("reader", "reader-pass"))
                .when().post("/auth/token")
                .then().statusCode(200).extract().path("role");

        assertThat(role).as("the role of the token issued for the record's credentials").isEqualTo("READER");
    }

    @Test
    void aBookReadIntoARecordKeepsEveryFieldAndThePriceAsAnExactDecimal() {
        ShelfBook book = given().spec(shelf()).when().get("/books/3")
                .then().statusCode(200).extract().as(ShelfBook.class);

        assertThat(book).as("book 3 read into a record").isEqualTo(new ShelfBook(3, "Boundaries and Other Lies",
                "Petar Kolev", "9780000000003", new BigDecimal("18.90"), 7, List.of("test-design")));
    }

    @Test
    void theDefaultMapperIsJackson3() {
        // Jackson 3 writes an Instant as ISO 8601 text with no extra module; Jackson 2 refuses it.
        List<String> sent = new ArrayList<>();
        Filter keepTheBody = (request, response, context) -> {
            sent.add(request.getBody());
            return context.next(request, response);
        };

        given().spec(shelf()).filter(keepTheBody).contentType(ContentType.JSON).body(new Stamp(Instant.EPOCH))
                .when().post("/auth/token");

        assertThat(sent).as("the body the default mapper wrote").containsExactly("{\"at\":\"1970-01-01T00:00:00Z\"}");
    }

    private static RequestSpecification shelf() {
        return new RequestSpecBuilder().setBaseUri(System.getProperty(ServerUrl.PROPERTY)).setBasePath("/shelf").build();
    }
}
