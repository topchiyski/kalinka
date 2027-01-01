package academy.junit;

import io.restassured.http.ContentType;
import io.restassured.mapper.ObjectMapperType;
import io.restassured.path.json.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves what ENGINE-REQUIREMENT-9 left unverified: REST Assured maps Java records with the Jackson that the
 * course module has on its test classpath. academy-junit's test classpath matches the course
 * module's: Jackson 3 through academy-core, and Jackson 2 through REST Assured's
 * json-schema-validator.
 */
class RestAssuredJacksonTest {

    /** Shaped like the course's NewBook (lesson 04). */
    record NewBook(String title, String author, BigDecimal price, int stock, List<String> tags) {
    }

    static final NewBook BOOK = new NewBook("Testing in the Dark", "Mira Ivanova", new BigDecimal("24.50"), 12,
            List.of("testing", "craft"));

    StubServer server;

    @BeforeEach
    void startStub() {
        server = StubServer.start();
    }

    @AfterEach
    void stopStub() {
        server.close();
    }

    void assertSentAsJson() {
        JsonPath sent = JsonPath.from(server.requestsTo("/shelf/echo").getFirst().body());
        assertThat(sent.getString("title")).isEqualTo("Testing in the Dark");
        assertThat(sent.getString("author")).isEqualTo("Mira Ivanova");
        assertThat(sent.getString("price")).isEqualTo("24.5");
        assertThat(sent.getInt("stock")).isEqualTo(12);
        assertThat(sent.getList("tags")).containsExactly("testing", "craft");
    }

    @Test
    void theDefaultMapperOnTheCourseClasspathWritesAndReadsARecord() {
        NewBook back = given().baseUri(server.url()).contentType(ContentType.JSON).body(BOOK)
                .when().post("/shelf/echo")
                .then().statusCode(200).extract().as(NewBook.class);

        assertSentAsJson();
        assertThat(back).isEqualTo(BOOK);
    }

    /** Jackson 3 writes java.time values out of the box; Jackson 2 without its jsr310 module refuses them. */
    record Stamped(java.time.Instant at) {
    }

    @Test
    void theDefaultMapperIsJackson3() {
        given().baseUri(server.url()).contentType(ContentType.JSON)
                .body(new Stamped(java.time.Instant.parse("2026-11-16T10:15:02Z")))
                .when().post("/shelf/echo")
                .then().statusCode(200);

        assertThat(JsonPath.from(server.requestsTo("/shelf/echo").getFirst().body()).getString("at"))
                .isEqualTo("2026-11-16T10:15:02Z");
        // The probe tells the two apart: the same body through Jackson 2 fails.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> given().baseUri(server.url())
                        .contentType(ContentType.JSON)
                        .body(new Stamped(java.time.Instant.EPOCH), ObjectMapperType.JACKSON_2)
                        .post("/shelf/echo"))
                .hasStackTraceContaining("java.time.Instant");
    }

    @Test
    void jackson3WritesAndReadsARecord() {
        NewBook back = given().baseUri(server.url()).contentType(ContentType.JSON).body(BOOK, ObjectMapperType.JACKSON_3)
                .when().post("/shelf/echo")
                .then().statusCode(200).extract().as(NewBook.class, ObjectMapperType.JACKSON_3);

        assertSentAsJson();
        assertThat(back).isEqualTo(BOOK);
    }
}
