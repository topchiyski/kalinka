package academy.server;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The server names itself with {@code X-Academy-Identity: kalinka} on the health endpoint and on
 * every answer under /shelf, refusals included, so the grading engine can tell it from another
 * program on the same port before it sends any credentials.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServerIdentityTest {

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    RawHttp http;

    @BeforeEach
    void client() {
        http = new RawHttp(port);
    }

    @Test
    void theHealthEndpointNamesTheServer() throws IOException {
        RawHttp.Response health = http.send("GET", "/actuator/health");

        assertThat(health.status()).as("status").isEqualTo(200);
        assertThat(health.header("X-Academy-Identity")).as("identity").isEqualTo("kalinka");
    }

    @Test
    void everyShelfAnswerNamesTheServer() throws IOException {
        for (String path : List.of("/shelf/books/1", "/shelf/books/9999", "/shelf/nothing")) {
            RawHttp.Response answer = http.send("GET", path);

            assertThat(answer.header("X-Academy-Identity")).as("identity on GET %s", path).isEqualTo("kalinka");
            assertThat(answer.headers().get("x-academy-identity")).as("identity headers on GET %s", path).hasSize(1);
        }
    }

    @Test
    void aRefusalOnTheShelfNamesTheServer() throws IOException {
        RawHttp.Response refused = http.sendExact("GET", "/shelf/books/1", null, "Host: evil.example:" + port);

        assertThat(refused.status()).as("status").isEqualTo(403);
        assertThat(refused.header("X-Academy-Identity")).as("identity").isEqualTo("kalinka");
    }

    @Test
    void theProgressApiDoesNotNameTheServer() throws IOException {
        assertThat(http.send("GET", "/api/progress").header("X-Academy-Identity")).isNull();
    }
}
