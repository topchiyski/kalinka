package academy.shelf;

import academy.shelf.AcceptHeader.JsonType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Accept rules the Shelf keeps from its earlier web framework: what is acceptable, and the
 * type and charset of a success and of a routing error.
 */
class AcceptHeaderTest {

    static AcceptHeader accept(String... values) {
        Map<String, List<String>> headers = values.length == 0 ? Map.of() : Map.of("Accept", Arrays.asList(values));
        return AcceptHeader.of(new ShelfRequest("GET", "/shelf/books/1", "", headers, new byte[0]));
    }

    @Test
    void noAcceptHeaderAcceptsJson() {
        assertThat(accept().allowsJson()).isTrue();
    }

    @Test
    void noAcceptHeaderGetsTheRoutingErrorAsPlainJson() {
        assertThat(accept().errorBodyType().map(JsonType::contentType)).contains("application/json");
    }

    @ParameterizedTest
    @ValueSource(strings = {"*/*", "*", "application/*", "application/json", "APPLICATION/JSON", "application/*+json",
            "application/json;q=0", "text/xml, application/json", " , application/json", "text/html;level=1, */*",
            "application/json;x=\"a,b\"", "application/json; charset=UTF-8", "application/json;flag",
            "application/json;q=1", "application/json;q=\"0.5\"", "application/json;x=\"\"", "application/json;a~b=1",
            "application/json;x=\"a\\\",b\"", "application/json;charset=\"UTF-8\""})
    void aRangeThatIncludesJsonAllowsIt(String value) {
        assertThat(accept(value).allowsJson()).as("Accept: %s", value).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/xml", "text/plain", "text/*", "application/problem+json", "json/application",
            "application/jsonx"})
    void aRangeThatExcludesJsonDoesNotAllowIt(String value) {
        assertThat(accept(value).allowsJson()).as("Accept: %s", value).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"garbage", "application/", "/json", "*/json", "appli cation/json", "application/jsön",
            "application/json;q=2", "application/json;q=-1", "application/json;q=high", "application/json;charset=nope",
            "application/json;charset=no?pe", "application/json;na me=1", "application/json;a=b c", "text/xml, garbage",
            "application/json;=x", "application/json;a(b=1",
            "application/json;a\u007Fb=1", "application/json;a\u001Fb=1",
            "application/json;charset=\"no pe\"", "a/b/c"})
    void aRangeThatDoesNotParseMakesTheWholeHeaderUnreadable(String value) {
        AcceptHeader header = accept(value, "application/json");

        assertThat(header.allowsJson()).as("Accept: %s", value).isFalse();
        assertThat(header.errorBodyType()).as("error body type for Accept: %s", value).isEmpty();
    }

    @Test
    void aQuotedValueWithASemicolonIsOneParameter() {
        assertThat(accept("application/json;x=\"a;b\"").allowsJson()).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "*/*|application/json",
            "application/json|application/json",
            "application/*|application/json",
            "text/html|application/json",
            "text/*|application/json",
            "application/problem+json|application/problem+json",
            "application/problem+json;q=0.5;charset=UTF-8|application/problem+json;charset=UTF-8",
            "application/problem+json;q=0.5, application/json|application/json",
            "*/*;q=0.1, application/json;charset=UTF-8;q=0.5|application/json;charset=UTF-8",
            "text/plain, application/vnd.x+json|application/vnd.x+json"})
    void theErrorBodyTakesTheMostSpecificJsonType(String value, String type) {
        assertThat(accept(value).errorBodyType().map(JsonType::contentType)).as("Accept: %s", value).contains(type);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "*/*|application/json",
            "application/*;charset=UTF-8|application/json",
            "application/json;charset=UTF-8|application/json;charset=UTF-8",
            "application/json, application/json;charset=UTF-8|application/json;charset=UTF-8",
            "application/json;charset=UTF-8;q=0.5, application/json|application/json",
            "*/*, application/json;Charset=UTF-8|application/json;Charset=UTF-8",
            "*/*;q=0.1, application/json;charset=UTF-8;q=0.5|application/json;charset=UTF-8",
            "application/json;charset=UTF-8;q=0.5, */*|application/json",
            "application/*;q=0.2, application/json;foo=1;q=0.3|application/json;foo=1",
            "text/xml, application/json;a=1;b=2|application/json;a=1;b=2"})
    void aSuccessTakesTheMostSpecificJsonRange(String value, String type) {
        assertThat(accept(value).successType().map(JsonType::contentType)).as("Accept: %s", value).contains(type);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UTF-16", "UTF-32", "ISO-8859-1", "windows-1252"})
    void aCharsetJsonIsNotWrittenInHasNoType(String charset) {
        AcceptHeader header = accept("application/json;charset=" + charset);

        assertThat(header.successType()).as("success type for %s", charset).isEmpty();
        assertThat(header.errorBodyType()).as("error body type for %s", charset).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"UTF-8|UTF-8", "utf8|UTF-8", "US-ASCII|UTF-8", "UTF-16BE|UTF-16BE",
            "UTF-16LE|UTF-16LE", "UTF-32BE|UTF-32BE", "UTF-32LE|UTF-32LE"})
    void aWritableCharsetIsWhatTheBytesAreWrittenIn(String named, String written) {
        assertThat(accept("application/json;charset=" + named).successType().map(JsonType::charset).map(Charset::name))
                .contains(written);
    }

    @Test
    void theBytesAreReencodedOnlyForAnotherCharset() {
        byte[] utf8 = "{\"a\":\"b\"}".getBytes(StandardCharsets.UTF_8);
        JsonType utf16 = accept("application/json;charset=UTF-16LE").successType().orElseThrow();

        assertThat(accept().successType().orElseThrow().encode(utf8)).as("UTF-8").isSameAs(utf8);
        assertThat(utf16.encode(utf8)).as("UTF-16LE").isEqualTo("{\"a\":\"b\"}".getBytes(StandardCharsets.UTF_16LE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/xml", "text/plain", "image/*"})
    void anErrorHasNoBodyForAClientThatAcceptsNoJson(String value) {
        assertThat(accept(value).errorBodyType()).as("Accept: %s", value).isEmpty();
    }
}
