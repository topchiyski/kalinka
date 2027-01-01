package academy.shelf;

import academy.shelf.ShelfError.FieldError;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * The JSON body of a write to a book, checked against the validation rules of
 * courses/api-rest-assured/shelf/shelf-api.md. It stores nothing: it says what the body asks for,
 * or why the Shelf refuses it.
 */
final class BookBody {

    /** What a POST or PUT body asks for: a whole book, or a refusal. */
    sealed interface Whole permits NewBook, Refused {
    }

    /** A valid book without its ID. Text is kept as sent; the trim is for the rules only. */
    record NewBook(String title, String author, String isbn, BigDecimal price, int stock, List<String> tags)
            implements Whole {

        Book withId(long id) {
            return new Book(id, title, author, isbn, price, stock, tags);
        }
    }

    /** What a PATCH body asks for: the fields to change, or a refusal. */
    sealed interface Patch permits Changes, Refused {
    }

    /** The fields a PATCH sends, each valid; a field it does not send keeps its value. */
    record Changes(Optional<String> title, Optional<String> author, Optional<String> isbn, Optional<BigDecimal> price,
                   Optional<Integer> stock, Optional<List<String>> tags) implements Patch {

        Book appliedTo(Book book) {
            return new Book(book.id(), title.orElse(book.title()), author.orElse(book.author()),
                    isbn.orElse(book.isbn()), price.orElse(book.price()), stock.orElse(book.stock()),
                    tags.orElse(book.tags()));
        }

        /** The names of the fields this PATCH does not send, in the order a book is written. */
        List<String> unsent() {
            SequencedMap<String, Optional<?>> fields = new LinkedHashMap<>();
            fields.put("title", title);
            fields.put("author", author);
            fields.put("isbn", isbn);
            fields.put("price", price);
            fields.put("stock", stock);
            fields.put("tags", tags);
            return fields.entrySet().stream().filter(field -> field.getValue().isEmpty()).map(Map.Entry::getKey)
                    .toList();
        }
    }

    /** A body the Shelf answers with 400 VALIDATION_FAILED. */
    record Refused(ShelfError error) implements Whole, Patch {
    }

    /** How a title's length is judged: after trimming, as the rules say, or as a planted bug judges it. */
    enum TitleMeasure {
        TRIMMED,
        EMPTY_SKIPPED,
        RAW_MINIMUM
    }

    /** Whether the highest price is itself a valid price. */
    enum HighestPrice {
        INCLUDED,
        EXCLUDED
    }

    /**
     * The limits a body's title and price are judged by: the stated ones, or a planted bug's.
     * A refusal always states the rule as written.
     */
    record Limits(TitleMeasure titleMeasure, int longestTitle, BigDecimal lowestPrice, HighestPrice highestPrice) {

        static final Limits STATED =
                new Limits(TitleMeasure.TRIMMED, 120, new BigDecimal("0.01"), HighestPrice.INCLUDED);
    }

    // One field's rule: what the field must be, and its value when it is.
    private record Rule<Value>(String field, String message, Function<JsonNode, Optional<Value>> read) {
    }

    // Floats as BigDecimal: a double would round 12.9900000000000000001 to 12.99 and accept it.
    private static final JsonMapper JSON =
            JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    private static final Pattern THIRTEEN_DIGITS = Pattern.compile("[0-9]{13}");
    private static final BigDecimal HIGHEST_PRICE = new BigDecimal("9999.99");
    /** The most stock a book may hold, by the stock rule. */
    static final BigDecimal MOST_STOCK = BigDecimal.valueOf(10_000);
    private static final int MOST_TAGS = 5;

    private static final Rule<String> TITLE = titleUnder(Limits.STATED);
    private static final Rule<String> AUTHOR =
            new Rule<>("author", "must be 1 to 80 characters after trimming", BookBody::author);
    private static final Rule<String> ISBN = new Rule<>("isbn", "must be exactly 13 digits", BookBody::isbn);
    private static final Rule<BigDecimal> PRICE = priceUnder(Limits.STATED);
    private static final Rule<Integer> STOCK =
            new Rule<>("stock", "must be a whole number from 0 to 10000", BookBody::stock);
    private static final Rule<List<String>> TAGS =
            new Rule<>("tags", "must be a list of at most 5 strings", BookBody::tags);

    private BookBody() {
    }

    /** A POST or PUT body judged by the stated limits: every required field, tags absent or null as an empty list. */
    static Whole whole(String text) {
        return whole(text, Limits.STATED);
    }

    /** A POST body judged by these limits of its title and price. */
    static Whole whole(String text, Limits limits) {
        Optional<JsonNode> body = object(text);
        if (body.isEmpty()) {
            return notAnObject();
        }
        Fields fields = new Fields(body.get());
        Optional<String> title = fields.required(titleUnder(limits));
        Optional<String> author = fields.required(AUTHOR);
        Optional<String> isbn = fields.required(ISBN);
        Optional<BigDecimal> price = fields.required(priceUnder(limits));
        Optional<Integer> stock = fields.required(STOCK);
        Optional<List<String>> tags = fields.tagsOrNone();
        if (fields.anyInvalid()) {
            return fields.refusal();
        }
        return new NewBook(title.orElseThrow(), author.orElseThrow(), isbn.orElseThrow(), price.orElseThrow(),
                stock.orElseThrow(), tags.orElseThrow());
    }

    /** A PATCH body: only the fields it sends, each by its rule; a field sent as null is refused. */
    static Patch patch(String text) {
        Optional<JsonNode> body = object(text);
        if (body.isEmpty()) {
            return notAnObject();
        }
        Fields fields = new Fields(body.get());
        Optional<String> title = fields.sent(TITLE);
        Optional<String> author = fields.sent(AUTHOR);
        Optional<String> isbn = fields.sent(ISBN);
        Optional<BigDecimal> price = fields.sent(PRICE);
        Optional<Integer> stock = fields.sent(STOCK);
        Optional<List<String>> tags = fields.sent(TAGS);
        if (fields.anyInvalid()) {
            return fields.refusal();
        }
        return new Changes(title, author, isbn, price, stock, tags);
    }

    private static Optional<JsonNode> object(String text) {
        try {
            JsonNode node = JSON.readTree(text);
            return node.isObject() ? Optional.of(node) : Optional.empty();
        } catch (JacksonException _) {
            return Optional.empty();
        }
    }

    private static Refused notAnObject() {
        return new Refused(new ShelfError("VALIDATION_FAILED", "The body must be a JSON object.", List.of()));
    }

    private static Optional<String> author(JsonNode node) {
        if (!node.isString()) {
            return Optional.empty();
        }
        int length = node.stringValue().strip().length();
        return length >= 1 && length <= 80 ? Optional.of(node.stringValue()) : Optional.empty();
    }

    private static Optional<String> isbn(JsonNode node) {
        return node.isString() && THIRTEEN_DIGITS.matcher(node.stringValue()).matches()
                ? Optional.of(node.stringValue()) : Optional.empty();
    }

    private static Rule<String> titleUnder(Limits limits) {
        return new Rule<>("title", "must be 1 to 120 characters after trimming", node -> title(node, limits));
    }

    private static Optional<String> title(JsonNode node, Limits limits) {
        if (!node.isString()) {
            return Optional.empty();
        }
        String title = node.stringValue();
        int trimmed = title.strip().length();
        boolean valid = switch (limits.titleMeasure()) {
            case TRIMMED -> trimmed >= 1 && trimmed <= limits.longestTitle();
            case EMPTY_SKIPPED -> title.isEmpty() || trimmed >= 1 && trimmed <= limits.longestTitle();
            case RAW_MINIMUM -> !title.isEmpty() && trimmed <= limits.longestTitle();
        };
        return valid ? Optional.of(title) : Optional.empty();
    }

    private static Rule<BigDecimal> priceUnder(Limits limits) {
        return new Rule<>("price", "must be a number from 0.01 to 9999.99 with at most 2 decimals",
                node -> price(node, limits));
    }

    private static Optional<BigDecimal> price(JsonNode node, Limits limits) {
        if (!node.isNumber()) {
            return Optional.empty();
        }
        BigDecimal price = node.decimalValue();
        boolean aboveLowest = price.compareTo(limits.lowestPrice()) >= 0;
        boolean belowHighest = limits.highestPrice() == HighestPrice.INCLUDED
                ? price.compareTo(HIGHEST_PRICE) <= 0 : price.compareTo(HIGHEST_PRICE) < 0;
        // Judged by its value: 12.990 has two decimals.
        return aboveLowest && belowHighest && price.stripTrailingZeros().scale() <= 2
                ? Optional.of(price.setScale(2)) : Optional.empty();
    }

    private static Optional<Integer> stock(JsonNode node) {
        if (!node.isNumber()) {
            return Optional.empty();
        }
        BigDecimal stock = node.decimalValue();
        // The range is checked on the exact value, before it becomes an int that could wrap around.
        boolean inRange = stock.signum() >= 0 && stock.compareTo(MOST_STOCK) <= 0;
        boolean whole = stock.stripTrailingZeros().scale() <= 0;
        return inRange && whole ? Optional.of(stock.intValueExact()) : Optional.empty();
    }

    private static Optional<List<String>> tags(JsonNode node) {
        if (!node.isArray() || node.size() > MOST_TAGS || !node.valueStream().allMatch(JsonNode::isString)) {
            return Optional.empty();
        }
        return Optional.of(node.valueStream().map(JsonNode::stringValue).toList());
    }

    // The fields of one body as they are read, in the order of the rules, with the errors found so far.
    private static final class Fields {

        private final JsonNode body;
        private final List<FieldError> errors = new ArrayList<>();

        Fields(JsonNode body) {
            this.body = body;
        }

        <Value> Optional<Value> required(Rule<Value> rule) {
            JsonNode node = body.path(rule.field());
            if (node.isMissingNode() || node.isNull()) {
                errors.add(new FieldError(rule.field(), "is required"));
                return Optional.empty();
            }
            return checked(rule, node);
        }

        /** The tags of a whole book; absent or null tags are no tags. */
        Optional<List<String>> tagsOrNone() {
            JsonNode node = body.path(TAGS.field());
            return node.isMissingNode() || node.isNull() ? Optional.of(List.of()) : checked(TAGS, node);
        }

        /** The value of a field the body sends, empty when it does not; null is not a value. */
        <Value> Optional<Value> sent(Rule<Value> rule) {
            JsonNode node = body.path(rule.field());
            return node.isMissingNode() ? Optional.empty() : checked(rule, node);
        }

        boolean anyInvalid() {
            return !errors.isEmpty();
        }

        Refused refusal() {
            return new Refused(
                    new ShelfError("VALIDATION_FAILED", "The book has invalid fields.", List.copyOf(errors)));
        }

        private <Value> Optional<Value> checked(Rule<Value> rule, JsonNode node) {
            Optional<Value> accepted = rule.read().apply(node);
            if (accepted.isEmpty()) {
                errors.add(new FieldError(rule.field(), rule.message()));
            }
            return accepted;
        }
    }
}
