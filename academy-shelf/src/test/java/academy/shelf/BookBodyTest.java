package academy.shelf;

import academy.shelf.BookBody.Changes;
import academy.shelf.BookBody.NewBook;
import academy.shelf.BookBody.Refused;
import academy.shelf.ShelfError.FieldError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/** The validation rules of a book's body (Shelf API, Validation rules for POST and PUT), one boundary at a time. */
class BookBodyTest {

    static final Map<String, String> RULES = Map.of(
            "title", "must be 1 to 120 characters after trimming",
            "author", "must be 1 to 80 characters after trimming",
            "isbn", "must be exactly 13 digits",
            "price", "must be a number from 0.01 to 9999.99 with at most 2 decimals",
            "stock", "must be a whole number from 0 to 10000",
            "tags", "must be a list of at most 5 strings");

    /** A valid body, as raw JSON values by field name, in the order of the rules. */
    static SequencedMap<String, String> valid() {
        SequencedMap<String, String> fields = new LinkedHashMap<>();
        fields.put("title", "\"Oracles in Practice\"");
        fields.put("author", "\"Iva Petkova\"");
        fields.put("isbn", "\"9781111111112\"");
        fields.put("price", "12.99");
        fields.put("stock", "3");
        fields.put("tags", "[\"oracles\"]");
        return fields;
    }

    static String json(Map<String, String> fields) {
        return fields.entrySet().stream()
                .map(field -> "\"" + field.getKey() + "\":" + field.getValue())
                .collect(Collectors.joining(",", "{", "}"));
    }

    static String bodyWith(String field, String rawValue) {
        SequencedMap<String, String> fields = valid();
        fields.put(field, rawValue);
        return json(fields);
    }

    static String bodyWithout(String field) {
        SequencedMap<String, String> fields = valid();
        fields.remove(field);
        return json(fields);
    }

    static String quoted(String text) {
        return "\"" + text + "\"";
    }

    static NewBook accepted(String body) {
        BookBody.Whole read = BookBody.whole(body);
        assertThat(read).as("the body %s", body).isInstanceOf(NewBook.class);
        return (NewBook) read;
    }

    static List<FieldError> refusedFields(String body) {
        BookBody.Whole read = BookBody.whole(body);
        assertThat(read).as("the body %s", body).isInstanceOf(Refused.class);
        return ((Refused) read).error().fields();
    }

    static Stream<Arguments> valuesInsideTheRules() {
        return Stream.of(
                arguments("title", quoted("A")),
                arguments("title", quoted("A".repeat(120))),
                arguments("title", quoted("  " + "A".repeat(120) + "  ")),
                arguments("author", quoted("B")),
                arguments("author", quoted("B".repeat(80))),
                arguments("isbn", quoted("9781111111111")),
                arguments("price", "0.01"),
                arguments("price", "9999.99"),
                arguments("price", "12.990"),
                arguments("stock", "0"),
                arguments("stock", "10000"),
                arguments("stock", "2.0"),
                arguments("tags", "[]"),
                arguments("tags", "[\"a\",\"b\",\"c\",\"d\",\"e\"]"));
    }

    static Stream<Arguments> valuesOutsideTheRules() {
        return Stream.of(
                arguments("title", quoted("")),
                arguments("title", quoted("   ")),
                arguments("title", quoted("A".repeat(121))),
                arguments("title", "5"),
                arguments("author", quoted("")),
                arguments("author", quoted("  ")),
                arguments("author", quoted("B".repeat(81))),
                arguments("author", "true"),
                arguments("isbn", quoted("978111111111")),
                arguments("isbn", quoted("97811111111111")),
                arguments("isbn", quoted("978-111111111")),
                arguments("isbn", quoted(" 9781111111111")),
                arguments("isbn", quoted("978111111111a")),
                arguments("isbn", "9781111111111"),
                arguments("price", "0.00"),
                arguments("price", "-1"),
                arguments("price", "10000.00"),
                arguments("price", "1.005"),
                arguments("price", "12.9900000000000000001"),
                arguments("price", quoted("12.99")),
                arguments("stock", "-1"),
                arguments("stock", "10001"),
                arguments("stock", "1.5"),
                arguments("stock", "2147483648"),
                arguments("stock", "4294967297"),
                arguments("stock", quoted("3")),
                arguments("tags", "[\"a\",\"b\",\"c\",\"d\",\"e\",\"f\"]"),
                arguments("tags", "[1]"),
                arguments("tags", "[null]"),
                arguments("tags", quoted("oracles")));
    }

    @ParameterizedTest
    @MethodSource("valuesInsideTheRules")
    void aValueInsideItsRuleIsAccepted(String field, String rawValue) {
        accepted(bodyWith(field, rawValue));
    }

    @ParameterizedTest
    @MethodSource("valuesOutsideTheRules")
    void aValueOutsideItsRuleIsRefusedWithTheRule(String field, String rawValue) {
        assertThat(refusedFields(bodyWith(field, rawValue))).containsExactly(new FieldError(field, RULES.get(field)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"title", "author", "isbn", "price", "stock"})
    void aRequiredFieldThatIsAbsentIsRequired(String field) {
        assertThat(refusedFields(bodyWithout(field))).containsExactly(new FieldError(field, "is required"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"title", "author", "isbn", "price", "stock"})
    void aRequiredFieldThatIsNullIsRequired(String field) {
        assertThat(refusedFields(bodyWith(field, "null"))).containsExactly(new FieldError(field, "is required"));
    }

    @Test
    void absentTagsAreAnEmptyList() {
        assertThat(accepted(bodyWithout("tags")).tags()).isEmpty();
    }

    @Test
    void nullTagsAreAnEmptyList() {
        assertThat(accepted(bodyWith("tags", "null")).tags()).isEmpty();
    }

    @Test
    void everyInvalidFieldIsNamedInTheOrderOfTheRules() {
        String body = "{\"tags\":7,\"stock\":-1,\"price\":0,\"isbn\":\"1\",\"author\":\"\",\"title\":\"\"}";

        assertThat(refusedFields(body)).extracting(FieldError::field)
                .containsExactly("title", "author", "isbn", "price", "stock", "tags");
    }

    @Test
    void aRefusedBodyNamesTheBookAsInvalid() {
        assertThat(((Refused) BookBody.whole("{}")).error().message()).isEqualTo("The book has invalid fields.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not json", "[]", "null", "\"a book\"", "12", "{\"title\":"})
    void aBodyThatIsNotAJsonObjectIsRefusedWithNoField(String body) {
        assertThat(BookBody.whole(body)).isEqualTo(new Refused(
                new ShelfError("VALIDATION_FAILED", "The body must be a JSON object.", List.of())));
    }

    @Test
    void textIsKeptAsSent() {
        NewBook book = accepted(bodyWith("title", quoted("  Oracles  ")));

        assertThat(book.title()).isEqualTo("  Oracles  ");
    }

    @ParameterizedTest
    @CsvSource({"12.990, 12.99", "15, 15.00", "1E+1, 10.00"})
    void aPriceIsKeptWithTwoDecimals(String sent, String kept) {
        assertThat(accepted(bodyWith("price", sent)).price()).hasToString(kept);
    }

    @Test
    void aStockWithAWholeValueIsKeptAsAWholeNumber() {
        assertThat(accepted(bodyWith("stock", "2.0")).stock()).isEqualTo(2);
    }

    @Test
    void anIdAndAnUnknownFieldAreIgnored() {
        assertThat(accepted("{\"id\":5,\"color\":\"red\"," + json(valid()).substring(1)))
                .isEqualTo(accepted(json(valid())));
    }

    static Book patched(String body, Book book) {
        BookBody.Patch read = BookBody.patch(body);
        assertThat(read).as("the patch %s", body).isInstanceOf(Changes.class);
        return ((Changes) read).appliedTo(book);
    }

    static List<FieldError> refusedPatchFields(String body) {
        BookBody.Patch read = BookBody.patch(body);
        assertThat(read).as("the patch %s", body).isInstanceOf(Refused.class);
        return ((Refused) read).error().fields();
    }

    @Test
    void aPatchKeepsTheFieldsItDoesNotSend() {
        Book book = ShelfTest.book(2);

        assertThat(patched("{\"price\":19.50}", book))
                .isEqualTo(new Book(2, book.title(), book.author(), book.isbn(), new BigDecimal("19.50"), book.stock(),
                        book.tags()));
    }

    @Test
    void aPatchAppliesEveryFieldItSends() {
        Book book = ShelfTest.book(2);

        assertThat(patched(json(valid()), book)).isEqualTo(accepted(json(valid())).withId(2));
    }

    @Test
    void zeroAndAnEmptyListAreApplied() {
        Book book = new Book(2, "T", "A", "9781111111112", new BigDecimal("1.00"), 5, List.of("x"));

        assertThat(patched("{\"stock\":0,\"tags\":[]}", book))
                .isEqualTo(new Book(2, "T", "A", "9781111111112", new BigDecimal("1.00"), 0, List.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"id\":9,\"color\":\"red\"}"})
    void aPatchWithNoFieldOfTheRulesChangesNothing(String body) {
        assertThat(patched(body, ShelfTest.book(2))).isEqualTo(ShelfTest.book(2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"title", "author", "isbn", "price", "stock", "tags"})
    void aPatchFieldSentAsNullIsRefusedWithItsRule(String field) {
        assertThat(refusedPatchFields("{\"" + field + "\":null}"))
                .containsExactly(new FieldError(field, RULES.get(field)));
    }

    @ParameterizedTest
    @MethodSource("valuesOutsideTheRules")
    void aPatchFieldOutsideItsRuleIsRefusedWithTheRule(String field, String rawValue) {
        assertThat(refusedPatchFields("{\"" + field + "\":" + rawValue + "}"))
                .containsExactly(new FieldError(field, RULES.get(field)));
    }

    @Test
    void everyInvalidPatchFieldIsNamedInTheOrderOfTheRules() {
        String body = "{\"tags\":7,\"stock\":-1,\"price\":0,\"isbn\":\"1\",\"author\":\"\",\"title\":\"\"}";

        assertThat(refusedPatchFields(body)).extracting(FieldError::field)
                .containsExactly("title", "author", "isbn", "price", "stock", "tags");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "[]", "null", "12"})
    void aPatchThatIsNotAJsonObjectIsRefusedWithNoField(String body) {
        assertThat(BookBody.patch(body)).isEqualTo(new Refused(
                new ShelfError("VALIDATION_FAILED", "The body must be a JSON object.", List.of())));
    }

    @Test
    void aNewBookTakesTheIdItIsGiven() {
        Book book = accepted(json(valid())).withId(26);

        assertThat(book).isEqualTo(new Book(26, "Oracles in Practice", "Iva Petkova", "9781111111112",
                new BigDecimal("12.99"), 3, List.of("oracles")));
    }
}
