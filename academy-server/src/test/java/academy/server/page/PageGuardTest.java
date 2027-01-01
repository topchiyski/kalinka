package academy.server.page;

import academy.server.RawHttp;
import academy.server.ide.PageOpenerSeam;
import academy.server.ide.SeenLaunches;
import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The localhost guard over the page addresses (security spec SECURITY-02, SECURITY-03): a page, its live part and every
 * file it loads are refused to a foreign Host, as every other request is, and the address that opens an exercise's file
 * answers only Kalinka's own page. The opener here records each launch and starts nothing.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PageOpenerSeam.class)
class PageGuardTest {

    private static final String HTMX = "/webjars/htmx.org/2.0.11/dist/htmx.min.js";
    private static final String LESSON = "/lessons/rest-assured/01-first-request";
    private static final String OPEN = LESSON + "/exercises/1/open";
    private static final String CLIENT = "X-Academy-Client: academy-page";
    private static final List<String> SERVED = List.of("/", "/today", "/lessons", "/lessons/list", LESSON,
            "/results", "/results/list", HTMX, "/kalinka-live.js", "/kalinka-clips.js", "/kalinka.css");

    @TempDir
    static Path home;

    /** The test's own academy home, never the learner's. */
    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    SeenLaunches seen;

    @BeforeEach
    void forgetEarlierLaunches() {
        seen.reset();
    }

    /** A foreign Host gets 403 and no body on a page, its live part and every file the page loads. */
    @TestCase("SECURITY-02")
    @Test
    void aForeignHostGetsNoPartOfAPage() throws IOException {
        RawHttp http = new RawHttp(port);
        List<String> paths = List.of("/", "/today", "/today/next-item", "/lessons", "/lessons/list", LESSON,
                "/results", "/results/list", HTMX, "/kalinka-live.js", "/kalinka-clips.js", "/kalinka.css");
        List<String> hosts = List.of("attacker.example", "attacker.example:" + port,
                "localhost.attacker.example:" + port);

        for (String path : paths) {
            for (String host : hosts) {
                RawHttp.Response answer = http.sendExact("GET", path, null, "Host: " + host);

                assertThat(answer.status()).as("GET %s with Host %s", path, host).isEqualTo(403);
                assertThat(answer.body()).as("GET %s with Host %s: a refusal has no body", path, host).isEmpty();
            }
        }
    }

    /** Control: the local Host gets the page and every file it loads. */
    @TestCase("SECURITY-02")
    @Test
    void theLocalHostGetsEveryPartOfAPage() throws IOException {
        RawHttp http = new RawHttp(port);

        for (String path : SERVED) {
            RawHttp.Response answer = http.send("GET", path);

            assertThat(answer.status()).as("control: GET %s with Host localhost:%s", path, port).isEqualTo(200);
        }
    }

    /** A foreign Host opens no file, even with the page's own Origin and client header. */
    @TestCase("SECURITY-02")
    @Test
    void aForeignHostOpensNoFile() throws IOException {
        RawHttp.Response refused = new RawHttp(port).sendExact("POST", OPEN, null, "Host: attacker.example:" + port,
                pageOrigin(), CLIENT);

        assertRefusedWithNoLaunch(refused);
        assertThePageItselfOpensTheFile();
    }

    /** A page of another site opens no file. */
    @TestCase("SECURITY-03")
    @Test
    void aForeignOriginOpensNoFile() throws IOException {
        RawHttp.Response refused = new RawHttp(port).send("POST", OPEN, "Origin: http://attacker.example", CLIENT);

        assertRefusedWithNoLaunch(refused);
        assertThePageItselfOpensTheFile();
    }

    /** A POST without the client header opens no file. */
    @TestCase("SECURITY-03")
    @Test
    void aPostWithoutTheClientHeaderOpensNoFile() throws IOException {
        RawHttp.Response refused = new RawHttp(port).send("POST", OPEN, pageOrigin());

        assertRefusedWithNoLaunch(refused);
        assertThePageItselfOpensTheFile();
    }

    private void assertRefusedWithNoLaunch(RawHttp.Response refused) {
        assertThat(refused.status()).as("the guard refuses the request").isEqualTo(403);
        assertThat(refused.body()).as("a refusal has no body").isEmpty();
        assertThat(seen.launches()).as("a refused request opens nothing").isEmpty();
    }

    // The control: the same address, sent as Kalinka's own page sends it, does open the file.
    private void assertThePageItselfOpensTheFile() throws IOException {
        RawHttp.Response opened = new RawHttp(port).send("POST", OPEN, pageOrigin(), CLIENT);

        assertThat(opened.status()).as("control: the page's own request").isEqualTo(200);
        assertThat(seen.launches()).as("control: the page's own request opens one file").hasSize(1);
    }

    private String pageOrigin() {
        return "Origin: http://localhost:" + port;
    }
}
