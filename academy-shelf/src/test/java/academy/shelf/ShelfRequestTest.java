package academy.shelf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** How the Shelf reads a request: headers, path, query and body, as its earlier web framework did. */
class ShelfRequestTest {

    static final Map<String, List<String>> FORM = Map.of("Content-Type", List.of("application/x-www-form-urlencoded"));

    static ShelfRequest request(String method, String path, String query, Map<String, List<String>> headers,
                                String body) {
        return new ShelfRequest(method, path, query, headers, body.getBytes(StandardCharsets.UTF_8));
    }

    static ShelfRequest withQuery(String query) {
        return request("GET", "/shelf/bugs", query, Map.of(), "");
    }

    @Test
    void headerNamesCompareWithoutCase() {
        ShelfRequest request = request("GET", "/", "", Map.of("x-academy-bug", List.of("a")), "");

        assertThat(request.header("X-Academy-Bug")).as("header(X-Academy-Bug)").contains("a");
        assertThat(request.values("X-ACADEMY-BUG")).as("values(X-ACADEMY-BUG)").containsExactly("a");
    }

    @Test
    void valuesOfOneNameInDifferentCaseAreKeptInOrder() {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        headers.put("Accept", List.of("text/xml"));
        headers.put("accept", List.of("application/json"));

        assertThat(request("GET", "/", "", headers, "").values("Accept"))
                .containsExactly("text/xml", "application/json");
    }

    @Test
    void anAbsentHeaderHasNoValue() {
        ShelfRequest request = request("GET", "/", "", Map.of(), "");

        assertThat(request.header("Origin")).as("header(Origin)").isEmpty();
        assertThat(request.values("Origin")).as("values(Origin)").isEmpty();
    }

    @Test
    void theBodyIsACopyBothWays() {
        byte[] sent = "abc".getBytes(StandardCharsets.UTF_8);
        ShelfRequest request = new ShelfRequest("POST", "/", "", Map.of(), sent);

        sent[0] = 'x';
        request.body()[1] = 'x';

        assertThat(new String(request.body(), StandardCharsets.UTF_8)).isEqualTo("abc");
    }

    @Test
    void twoRequestsWithTheSameContentAreEqual() {
        ShelfRequest one = request("POST", "/shelf/reset", "a=b", Map.of("Host", List.of("localhost:8080")), "x");
        ShelfRequest other = request("POST", "/shelf/reset", "a=b", Map.of("host", List.of("localhost:8080")), "x");

        assertThat(one).as("same content, header name in another case").isEqualTo(other).hasSameHashCodeAs(other);
        assertThat(one).as("another body")
                .isNotEqualTo(request("POST", "/shelf/reset", "a=b", Map.of("Host", List.of("localhost:8080")), "y"));
    }

    @Test
    void itReadsAsTheRequestInOneLine() {
        ShelfRequest request = request("POST", "/shelf/reset", "a=b", Map.of("Host", List.of("localhost:8080")), "x");

        assertThat(request).hasToString("POST /shelf/reset?a=b {host=[localhost:8080]} (1 bytes)");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "/shelf/books/1|,shelf,books,1",
            "/shelf/books/%31;x=y|,shelf,books,1",
            "/shelf//books/1|,shelf,,books,1",
            "/shelf/books/1/|,shelf,books,1,",
            "/shelf/n%C3%A9|,shelf,né",
            "/shelf/a+b|,shelf,a+b",
            "/shelf/%zz|,shelf,%zz",
            "/shelf/%4|,shelf,%4",
            "/shelf/;a=b|,shelf,",
            "/shelf/a%20b|,shelf,a b"})
    void theSegmentsAreDecodedOneByOneWithoutPathParameters(String path, String segments) {
        assertThat(request("GET", path, "", Map.of(), "").segments()).containsExactly(segments.split(",", -1));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "item=rest-assured/01-first-request/exercise-1|rest-assured/01-first-request/exercise-1",
            "item=|''",
            "item|''",
            "item=a&item=b|a,b",
            "x=1&item=a+b|a b",
            "item=%C3%A9|é",
            "&&item=a&|a"})
    void aParameterIsReadAsAServletContainerParsesIt(String query, String value) {
        assertThat(withQuery(query).parameter("item")).contains(value);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"''", "other=1", "item=%zz", "item=%C3", "items=1", "%69tem=%",
            "item=%zz&item=ok", "item=ok&x=%zz", "=x&item=ok", "item=ok&=x"})
    void aParameterIsAbsentWhenTheQueryHasNoneOrDoesNotParse(String query) {
        assertThat(withQuery(query).parameter("item")).isEmpty();
    }

    @Test
    void anEscapeThatStartsWithZeroDecodes() {
        assertThat(withQuery("item=x%09y").parameter("item")).contains("x\ty");
    }

    @Test
    void anEncodedParameterNameStillMatches() {
        assertThat(withQuery("%69tem=x").parameter("item")).contains("x");
    }

    @Test
    void theBodyIsTextInUtf8WhenNoCharsetIsNamed() {
        assertThat(request("POST", "/", "", Map.of("Content-Type", List.of("application/json")), "é").bodyText())
                .isEqualTo("é");
    }

    @Test
    void theBodyIsTextInTheCharsetTheContentTypeNames() {
        byte[] latin1 = "é".getBytes(StandardCharsets.ISO_8859_1);
        ShelfRequest request = new ShelfRequest("POST", "/", "",
                Map.of("Content-Type", List.of("text/plain; charset=\"ISO-8859-1\"")), latin1);

        assertThat(request.bodyText()).isEqualTo("é");
    }

    @Test
    void aContentTypeThatDoesNotParseIsNotReadable() {
        assertThat(request("POST", "/", "", Map.of("Content-Type", List.of("garbage")), "").hasReadableContentType())
                .as("garbage").isFalse();
        assertThat(request("POST", "/", "", Map.of("Content-Type", List.of("application/json;charset=nope")), "")
                .hasReadableContentType()).as("an unknown charset").isFalse();
    }

    @Test
    void noContentTypeOrOneThatParsesIsReadable() {
        assertThat(request("POST", "/", "", Map.of(), "").hasReadableContentType()).as("none").isTrue();
        assertThat(request("POST", "/", "", Map.of("Content-Type", List.of("text/plain;charset=UTF-8")), "")
                .hasReadableContentType()).as("text/plain;charset=UTF-8").isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json;charset=nope", "application/json;charset=no?pe"})
    void anUnknownCharsetFallsBackToUtf8(String contentType) {
        ShelfRequest request = request("POST", "/", "", Map.of("Content-Type", List.of(contentType)), "é");

        assertThat(request.bodyText()).as("body text under Content-Type %s", contentType).isEqualTo("é");
    }

    @Test
    void aFormPostWithoutAQueryHasNoBodyText() {
        assertThat(request("POST", "/", "", FORM, "a=b").bodyText()).isEmpty();
    }

    @Test
    void aFormPostWithAQueryIsReadAsSent() {
        assertThat(request("POST", "/", "x=1", FORM, "a=b").bodyText()).isEqualTo("a=b");
    }

    @Test
    void aFormBodyOfAnotherMethodIsReadAsSent() {
        assertThat(request("PUT", "/", "", FORM, "a=b").bodyText()).isEqualTo("a=b");
    }

    /** FUNCTIONAL-REQUIREMENT-20: Location headers are absolute URLs built from the Host the request came to. */
    @Test
    void anAbsoluteUrlIsBuiltFromTheHost() {
        ShelfRequest request = request("POST", "/shelf/books", "", Map.of("Host", List.of("localhost:8080")), "");

        assertThat(request.absoluteUrl("/shelf/books/26")).hasToString("http://localhost:8080/shelf/books/26");
    }

    @Test
    void anAbsoluteUrlKeepsAnyPortTheRequestCameTo() {
        ShelfRequest request = request("POST", "/shelf/orders", "", Map.of("Host", List.of("127.0.0.1:51234")), "");

        assertThat(request.absoluteUrl("/shelf/orders/1")).hasToString("http://127.0.0.1:51234/shelf/orders/1");
    }

    @Test
    void aRequestWithoutHostHasNoAbsoluteUrl() {
        assertThatThrownBy(() -> request("POST", "/shelf/books", "", Map.of(), "").absoluteUrl("/shelf/books/26"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Host");
    }
}
