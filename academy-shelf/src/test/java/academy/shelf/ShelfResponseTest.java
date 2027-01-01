package academy.shelf;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A Shelf response keeps its headers in the order they are sent and never shares its body. */
class ShelfResponseTest {

    static final byte[] BODY = "{}".getBytes(StandardCharsets.UTF_8);

    @Test
    void headersAreSentInTheOrderTheyWereAdded() {
        ShelfResponse response = ShelfResponse.of(405, "application/json", BODY).withFirstHeader("Allow", "GET")
                .withHeader("X-Last", "1");

        assertThat(response.headers().sequencedKeySet()).containsExactly("Allow", "Content-Type", "X-Last");
    }

    @Test
    void withoutBodyKeepsEverythingButTheBody() {
        ShelfResponse response = ShelfResponse.of(200, "application/json", BODY).withoutBody();

        assertThat(response.status()).as("status").isEqualTo(200);
        assertThat(response.headers()).as("headers").containsExactly(Map.entry("Content-Type", "application/json"));
        assertThat(response.body()).as("body").isEmpty();
    }

    @Test
    void theBodyIsACopyBothWays() {
        byte[] body = "abc".getBytes(StandardCharsets.UTF_8);
        ShelfResponse response = new ShelfResponse(200, new LinkedHashMap<>(), body);

        body[0] = 'x';
        response.body()[1] = 'x';

        assertThat(response.bodyText()).isEqualTo("abc");
    }

    @Test
    void twoResponsesWithTheSameContentAreEqual() {
        ShelfResponse one = ShelfResponse.of(200, "application/json", BODY);
        ShelfResponse same = ShelfResponse.of(200, "application/json", "{}".getBytes(StandardCharsets.UTF_8));

        assertThat(one).as("same content").isEqualTo(same).hasSameHashCodeAs(same).isNotEqualTo("200");
        assertThat(one).as("another status").isNotEqualTo(ShelfResponse.of(201, "application/json", BODY));
        assertThat(one).as("another header").isNotEqualTo(ShelfResponse.of(200, "text/plain", BODY));
        assertThat(one).as("another body").isNotEqualTo(ShelfResponse.of(200, "application/json", new byte[0]));
    }

    @Test
    void itReadsAsTheResponseInOneLine() {
        assertThat(ShelfResponse.of(200, "application/json", BODY))
                .hasToString("200 {Content-Type=application/json} {}");
    }

    @Test
    void anAbsentHeaderHasNoValue() {
        assertThat(ShelfResponse.empty(204).header("Content-Type")).isEmpty();
    }
}
