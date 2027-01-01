package academy.restassured.support;

import java.math.BigDecimal;
import java.util.List;

/**
 * Request body for POST /books. REST Assured serializes it to JSON with Jackson.
 * Introduced in lesson rest-assured/04-creating-resources; reused by lessons 05 to 08.
 */
public record NewBook(String title, String author, String isbn, BigDecimal price, int stock, List<String> tags) {

    /** A valid book with every field set, for tests that change one field at a time. */
    public static NewBook valid() {
        return new NewBook("A Valid Book", "Iva Petkova", "9781111111113", new BigDecimal("10.00"), 1, List.of());
    }

    public NewBook withTitle(String newTitle) {
        return new NewBook(newTitle, author, isbn, price, stock, tags);
    }

    public NewBook withPrice(BigDecimal newPrice) {
        return new NewBook(title, author, isbn, newPrice, stock, tags);
    }
}
