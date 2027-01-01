package academy.server.page;

import academy.server.RawHttp;
import academy.testkit.RepoRoot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The files a server-built page loads, and the rules its templates keep: htmx from its pinned webjar, the page
 * script and stylesheet from the server, no other host anywhere, no unescaped text and no word of a template's own.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PageAssetsTest {

    private static final String HTMX = "/webjars/htmx.org/2.0.11/dist/htmx.min.js";
    private static final Path RESOURCES = RepoRoot.find().resolve("academy-server/src/main/resources");
    private static final Path TEMPLATES = RESOURCES.resolve("templates");
    private static final List<Path> PAGE_FILES = List.of(RESOURCES.resolve("static/kalinka-live.js"),
            RESOURCES.resolve("static/kalinka-clips.js"), RESOURCES.resolve("static/kalinka.css"));
    // A scheme names a place outside the page's own server; a network path ("//host") does too.
    private static final Pattern ANOTHER_HOST = Pattern.compile(
            "(?i)\\b(?:https?|wss?|ftp):|(?:src|href|action)\\s*=\\s*[\"']//|url\\(\\s*[\"']?//|\\(\\s*[\"']//");
    private static final Pattern DOCTYPE_OR_COMMENT = Pattern.compile("(?s)<!DOCTYPE[^>]*>|<!--.*?-->");

    @TempDir
    static Path home;

    /** The test's own academy home, never the learner's. */
    @DynamicPropertySource
    static void home(DynamicPropertyRegistry registry) {
        registry.add("academy.home", () -> home.toString());
    }

    @LocalServerPort
    int port;

    /** htmx comes from the webjar the pom pins, at its versioned path. */
    @Test
    void htmxIsServedFromItsPinnedWebjarPath() throws IOException {
        RawHttp.Response answer = new RawHttp(port).send("GET", HTMX);

        assertThat(answer.status()).as("GET %s, the htmx file of the webjar in the pom", HTMX).isEqualTo(200);
        assertThat(answer.header("Content-Type")).as("GET %s is served as JavaScript", HTMX).contains("javascript");
    }

    /** The page script and the stylesheet come from the server, with their content types. */
    @Test
    void thePageScriptAndStylesheetAreServed() throws IOException {
        RawHttp http = new RawHttp(port);

        RawHttp.Response script = http.send("GET", "/kalinka-live.js");
        RawHttp.Response stylesheet = http.send("GET", "/kalinka.css");

        assertThat(script.status()).as("GET /kalinka-live.js").isEqualTo(200);
        assertThat(script.header("Content-Type")).as("GET /kalinka-live.js is JavaScript").contains("javascript");
        assertThat(stylesheet.status()).as("GET /kalinka.css").isEqualTo(200);
        assertThat(stylesheet.header("Content-Type")).as("GET /kalinka.css is a stylesheet").contains("text/css");
    }

    /** No template, script or stylesheet names a host other than the page's own server. */
    @Test
    void noTemplateOrPageFileNamesAnotherHost() {
        List<String> found = new ArrayList<>();
        for (Path file : pageFilesAndTemplates()) {
            Matcher host = ANOTHER_HOST.matcher(read(file));
            while (host.find()) {
                found.add(RESOURCES.relativize(file) + ": " + host.group());
            }
        }

        assertThat(found).as("every file a page loads comes from the page's own server: no content delivery network")
                .isEmpty();
    }

    /** No template writes text unescaped. */
    @Test
    void noTemplateWritesTextUnescaped() {
        List<String> unescaped = templates().stream().filter(template -> read(template).contains("th:utext"))
                .map(template -> RESOURCES.relativize(template).toString()).toList();

        assertThat(unescaped).as("templates that write text unescaped, so a lesson title could become markup")
                .isEmpty();
    }

    /** No template holds a word of its own: every text comes from messages.properties or the model. */
    @Test
    void noTemplateHoldsAWordOfItsOwn() {
        List<String> words = new ArrayList<>();
        for (Path template : templates()) {
            String markup = DOCTYPE_OR_COMMENT.matcher(read(template)).replaceAll("");
            for (String text : textOutsideTags(markup)) {
                words.add(RESOURCES.relativize(template) + ": \"" + text + "\"");
            }
        }

        assertThat(templates()).as("control: the templates were found").isNotEmpty();
        assertThat(words).as("text written in a template instead of read from messages.properties or the model")
                .isEmpty();
    }

    // Every run of characters between one tag's end and the next tag's start that is not only white space.
    private static List<String> textOutsideTags(String markup) {
        List<String> texts = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        boolean insideTag = false;
        for (char character : markup.toCharArray()) {
            if (character == '<') {
                insideTag = true;
                keepIfNotBlank(text, texts);
            } else if (character == '>') {
                insideTag = false;
            } else if (!insideTag) {
                text.append(character);
            }
        }
        keepIfNotBlank(text, texts);
        return texts;
    }

    private static void keepIfNotBlank(StringBuilder text, List<String> texts) {
        if (!text.toString().isBlank()) {
            texts.add(text.toString().strip());
        }
        text.setLength(0);
    }

    private static List<Path> pageFilesAndTemplates() {
        List<Path> files = new ArrayList<>(templates());
        files.addAll(PAGE_FILES);
        return files;
    }

    private static List<Path> templates() {
        try (Stream<Path> files = Files.walk(TEMPLATES)) {
            return files.filter(file -> file.toString().endsWith(".html")).sorted().toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot list the templates under " + TEMPLATES, unreadable);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read " + file, unreadable);
        }
    }
}
