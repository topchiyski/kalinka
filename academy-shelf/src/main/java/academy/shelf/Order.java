package academy.shelf;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * A placed order (Shelf API, Orders): its lines as priced when it was placed, and the pricing rules' amounts.
 * Each amount has two decimals. An order never changes once it is placed.
 */
@JsonPropertyOrder({"id", "owner", "lines", "subtotal", "discount", "total", "status"})
record Order(long id, String owner, List<Line> lines, BigDecimal subtotal, BigDecimal discount, BigDecimal total) {

    private static final BigDecimal NO_MONEY = new BigDecimal("0.00");
    private static final BigDecimal DISCOUNT_FROM = new BigDecimal("50.00");
    private static final BigDecimal DISCOUNT_RATE = new BigDecimal("0.10");

    /** One line of an order: the book, how many, the book's price then, and pricing rule 1's product. */
    record Line(long bookId, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {

        static Line priced(long bookId, int quantity, BigDecimal unitPrice, Pricing pricing) {
            int copiesPriced = pricing == Pricing.QUANTITY_UNREAD ? 1 : quantity;
            return new Line(bookId, quantity, unitPrice, unitPrice.multiply(BigDecimal.valueOf(copiesPriced)));
        }
    }

    Order {
        lines = List.copyOf(lines);
    }

    /** The order of these lines, with its amounts by pricing rules 2 to 4. */
    static Order priced(long id, String owner, List<Line> lines, Pricing pricing) {
        long linesCounted = pricing == Pricing.FIRST_LINE_ONLY ? 1 : lines.size();
        BigDecimal subtotal = lines.stream().limit(linesCounted).map(Line::lineTotal).reduce(NO_MONEY, BigDecimal::add);
        BigDecimal discount = discountOf(subtotal, pricing);
        return new Order(id, owner, lines, subtotal, discount, subtotal.subtract(discount));
    }

    private static BigDecimal discountOf(BigDecimal subtotal, Pricing pricing) {
        int againstTheThreshold = subtotal.compareTo(DISCOUNT_FROM);
        boolean discounted = pricing == Pricing.DISCOUNT_ABOVE_THE_THRESHOLD
                ? againstTheThreshold > 0 : againstTheThreshold >= 0;
        if (!discounted) {
            return NO_MONEY;
        }
        RoundingMode rounding = pricing == Pricing.DISCOUNT_CUT ? RoundingMode.DOWN : RoundingMode.HALF_UP;
        return subtotal.multiply(DISCOUNT_RATE).setScale(2, rounding);
    }

    /** Every order the Shelf answers is placed: it has no other status. */
    @JsonProperty("status")
    String status() {
        return "PLACED";
    }
}
