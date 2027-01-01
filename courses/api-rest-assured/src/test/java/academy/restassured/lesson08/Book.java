package academy.restassured.lesson08;

import java.math.BigDecimal;
import java.util.List;

/**
 * A book as Shelf returns it. Lesson rest-assured/08-maintainable-suites-and-final-project.
 * The compact constructor strips trailing zeros from the price, because BigDecimal.equals
 * treats 24.5 and 24.50 as different values, and record equality uses equals.
 */
record Book(int id, String title, String author, String isbn, BigDecimal price, int stock, List<String> tags) {

    Book {
        price = price == null ? null : price.stripTrailingZeros();
    }
}
