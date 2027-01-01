package academy.shelf;

import academy.shelf.ShelfError.FieldError;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The JSON body of {@code POST /orders}, checked against the Shelf API's rules and the books on the Shelf.
 * The rules are in courses/api-rest-assured/shelf/shelf-api.md. It stores nothing: it says which lines the body asks
 * for, or why the Shelf refuses it.
 */
final class OrderBody {

    /** What a body asks for: its lines, or a refusal. */
    sealed interface Asked permits Lines, Refused {
    }

    /** The lines of a valid body, in the order sent. */
    record Lines(List<Line> lines) implements Asked {

        Lines {
            lines = List.copyOf(lines);
        }
    }

    /** One line asked for: a book that exists, and a quantity of 1 or more. */
    record Line(long bookId, int quantity) {
    }

    /** A body the Shelf answers with 400 VALIDATION_FAILED. */
    record Refused(ShelfError error) implements Asked {
    }

    // One field's rule: what the field must be, and its value when it is.
    private record Rule<Value>(String field, String message, Function<JsonNode, Optional<Value>> read) {
    }

    // Floats as BigDecimal, as for books: a double would read 5.0000000000000000001 as 5.
    private static final JsonMapper JSON =
            JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    private static final String LINES = "lines";
    // Every quantity above this gets the same 409: no book holds more than the stock rule allows.
    private static final BigDecimal ABOVE_ANY_STOCK = BookBody.MOST_STOCK.add(BigDecimal.ONE);
    private static final Rule<Integer> QUANTITY =
            new Rule<>("quantity", "must be a whole number of 1 or more", OrderBody::quantity);

    private OrderBody() {
    }

    /** The lines this body asks for, each naming one of these books, or why the Shelf refuses it. */
    static Asked read(String text, Set<Long> books) {
        Optional<JsonNode> body = object(text);
        if (body.isEmpty()) {
            return new Refused(new ShelfError("VALIDATION_FAILED", "The body must be a JSON object.", List.of()));
        }
        JsonNode lines = body.get().path(LINES);
        if (lines.isMissingNode() || lines.isNull()) {
            return refused(List.of(new FieldError(LINES, "is required")));
        }
        if (!lines.isArray() || lines.isEmpty()) {
            return refused(List.of(new FieldError(LINES, "must be a list of 1 or more lines")));
        }
        return linesOf(lines, new Rule<>("bookId", "must be the id of a book", node -> bookId(node, books)));
    }

    private static Optional<JsonNode> object(String text) {
        try {
            JsonNode node = JSON.readTree(text);
            return node.isObject() ? Optional.of(node) : Optional.empty();
        } catch (JacksonException | NumberFormatException _) {
            // Jackson's BigDecimal parser throws NumberFormatException, not a JacksonException, for an exponent past
            // the int range: such a body cannot be read either.
            return Optional.empty();
        }
    }

    private static Asked linesOf(JsonNode sent, Rule<Long> bookId) {
        List<Line> lines = new ArrayList<>();
        List<FieldError> errors = new ArrayList<>();
        for (int index = 0; index < sent.size(); index++) {
            Optional<Long> book = field(sent.get(index), index, bookId, errors);
            Optional<Integer> quantity = field(sent.get(index), index, QUANTITY, errors);
            if (book.isPresent() && quantity.isPresent()) {
                lines.add(new Line(book.get(), quantity.get()));
            }
        }
        return errors.isEmpty() ? new Lines(lines) : refused(errors);
    }

    private static <Value> Optional<Value> field(JsonNode line, int index, Rule<Value> rule, List<FieldError> errors) {
        // A line that is not an object has none of its fields.
        String name = LINES + "[" + index + "]." + rule.field();
        JsonNode node = line.path(rule.field());
        if (node.isMissingNode() || node.isNull()) {
            errors.add(new FieldError(name, "is required"));
            return Optional.empty();
        }
        Optional<Value> accepted = rule.read().apply(node);
        if (accepted.isEmpty()) {
            errors.add(new FieldError(name, rule.message()));
        }
        return accepted;
    }

    private static Optional<Long> bookId(JsonNode node, Set<Long> books) {
        // Judged by its value, as stock is: 7.0 names book 7, and no number names a book that does not exist.
        if (!node.isNumber()) {
            return Optional.empty();
        }
        BigDecimal sent = node.decimalValue();
        return books.stream().filter(id -> BigDecimal.valueOf(id).compareTo(sent) == 0).findFirst();
    }

    private static Optional<Integer> quantity(JsonNode node) {
        if (!node.isNumber()) {
            return Optional.empty();
        }
        BigDecimal quantity = node.decimalValue();
        if (quantity.signum() <= 0 || !isWhole(quantity)) {
            return Optional.empty();
        }
        // Any larger quantity is kept as one past the most stock, so a sum of quantities stays small and still
        // fits no book: the stock rule answers 409 for it, however large it was.
        return Optional.of(quantity.min(ABOVE_ANY_STOCK).intValueExact());
    }

    private static boolean isWhole(BigDecimal number) {
        // A scale below 1 is whole as written. Stripping the zeros of 100e2147483647 would push its scale past the int
        // range and throw, so only a number with decimals is stripped.
        return number.scale() < 1 || number.stripTrailingZeros().scale() < 1;
    }

    private static Refused refused(List<FieldError> errors) {
        return new Refused(new ShelfError("VALIDATION_FAILED", "The order has invalid fields.", List.copyOf(errors)));
    }
}
