package academy.shelf;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * A Shelf book (Shelf API, Books). {@code price} always has scale 2, so it is written with
 * exactly two decimals, for example {@code 24.50} (FUNCTIONAL-REQUIREMENT-22).
 */
public record Book(long id, String title, String author, String isbn, BigDecimal price, int stock,
                   List<String> tags) {

    public Book {
        price = money(price);
        tags = List.copyOf(tags);
    }

    private static BigDecimal money(BigDecimal value) {
        // UNNECESSARY refuses a price with more than two decimals instead of rounding it.
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }
}
