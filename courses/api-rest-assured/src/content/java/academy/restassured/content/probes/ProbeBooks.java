package academy.restassured.content.probes;

import io.restassured.specification.RequestSpecification;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;

/**
 * The book a write probe creates for itself, so it never reads a seed book that another bug changes on purpose.
 * Its title is 20 characters or fewer, and it has tags.
 */
final class ProbeBooks {

    static final String TITLE = "Probes Read Back";
    static final List<String> TAGS = List.of("probe", "kept");

    private ProbeBooks() {
    }

    /** Every field of a valid book, in a map a probe may change before it sends it. */
    static Map<String, Object> valid() {
        Map<String, Object> book = new LinkedHashMap<>();
        book.put("title", TITLE);
        book.put("author", "Iva Petkova");
        book.put("isbn", "9781111111119");
        book.put("price", new BigDecimal("12.99"));
        book.put("stock", 5);
        book.put("tags", TAGS);
        return book;
    }

    /** A valid book with one field changed. */
    static Map<String, Object> with(String field, Object sent) {
        Map<String, Object> book = valid();
        book.put(field, sent);
        return book;
    }

    /** Creates the valid book and answers the id in the reply; the reply has an id under every bug. */
    static int create(RequestSpecification systemUnderTest) {
        return given().spec(systemUnderTest).body(valid()).when().post("/books").then().extract().path("id");
    }
}
