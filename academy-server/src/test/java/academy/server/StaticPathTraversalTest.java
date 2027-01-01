package academy.server;

import academy.testkit.TestCase;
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

/** Static file requests cannot reach files outside the static folder (security spec SECURITY-07). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StaticPathTraversalTest {

    @TempDir
    static Path home;

    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    /**
     * SECURITY-07: traversal paths, raw and encoded (%2e%2e, double-encoded %252e%252e, backslashes,
     * ..;/), get 400 or 404 and never the content of a file outside the static folder.
     */
    @TestCase("SECURITY-07")
    @Test
    void traversalNeverServesFilesOutsideTheStaticFolder() throws IOException {
        RawHttp http = new RawHttp(port);
        List<String> targets = List.of(
                "/docs/../../etc/passwd",
                "/../pom.xml",
                "/../../pom.xml",
                "/%2e%2e/pom.xml",
                "/%2E%2E/pom.xml",
                "/%2e%2e%2fpom.xml",
                "/docs/%2e%2e/%2e%2e/etc/passwd",
                "/%252e%252e/pom.xml",
                "/%252e%252e%252fpom.xml",
                "/..%5cpom.xml",
                "/..\\pom.xml",
                "/docs/..\\..\\etc\\passwd",
                "/..;/pom.xml",
                "/docs/..;/..;/pom.xml",
                "/static/..;/application.properties",
                "/..%2fapplication.properties",
                "/%c0%ae%c0%ae/pom.xml",
                "/kalinka.css/../../application.properties",
                "/./../application.properties",
                "/application.properties",
                "/academy/server/AcademyServerApplication.class",
                "/META-INF/MANIFEST.MF");
        for (String target : targets) {
            RawHttp.Response response = http.send("GET", target);
            assertThat(response.status()).as("status of GET %s", target).isIn(400, 404);
            assertThat(response.bodyText()).as("body of GET %s", target)
                    .doesNotContain("<artifactId>", "server.address", "root:", "Manifest-Version", "academy.ingest");
        }
        RawHttp.Response style = http.send("GET", "/kalinka.css");
        assertThat(style.status()).as("control: a static file itself").isEqualTo(200);
        assertThat(style.bodyText()).as("control: the stylesheet of the pages").contains(":focus-visible");
    }
}
