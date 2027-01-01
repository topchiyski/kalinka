package academy.server.page;

import academy.server.Learner;
import academy.server.RawHttp;
import academy.testkit.RepoRoot;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The clips of a lesson page (screen contract spec TEST-CONDITION-CONTRACT-11, frontend spec
 * TEST-CONDITION-FRONTEND-20): a step has its button exactly while its clip can play, and every other step shows no
 * trace of one. The server runs on a copy of lessons 01 and 02 whose list names two clips of lesson 01. The theory's
 * video is on this computer; the real incident's is not.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LessonClipsTest {

    private static final Path LESSONS = Path.of("courses", "api-rest-assured", "lessons");
    private static final String LESSON_ONE = "/lessons/rest-assured/01-first-request";
    private static final String LESSON_TWO = "/lessons/rest-assured/02-response-bodies";
    private static final String THEORY = "01-first-request-theory-1-v1";
    private static final String REAL_INCIDENT = "01-first-request-real-incident-1-v1";
    private static final String ADDRESS = "/clips/rest-assured/";
    private static final String VIDEO = "the bytes of a clip";
    private static final String CAPTIONS = "WEBVTT\n\n00:00.000 --> 00:02.000\nA good question has a wrong answer.\n";

    @TempDir
    static Path home;

    @TempDir
    static Path clone;

    @TempDir
    static Path videos;

    /** The test's own home, clone and clip folder, never the learner's. */
    @DynamicPropertySource
    static void folders(DynamicPropertyRegistry registry) throws IOException {
        makeTheClone();
        Files.writeString(Files.createDirectories(videos.resolve("rest-assured")).resolve(THEORY + ".mp4"), VIDEO);
        registry.add("academy.home", () -> home.toString());
        registry.add("academy.repository", () -> clone.toString());
        registry.add("academy.clips.folder", () -> videos.toString());
    }

    @LocalServerPort
    int port;

    /** A step whose clip can play has the step's name, and a button that says how long the clip runs. */
    @TestCase("TEST-CONDITION-CONTRACT-11")
    @Test
    void aStepWhoseClipCanPlayHasItsButton() {
        String page = Learner.get(port, LESSON_ONE);

        assertThat(page).as("the step's name").contains("<h2 class=\"clip-step\" id=\"clip-step-1\">Theory</h2>");
        assertThat(page).as("the button's name, with its step").contains("aria-labelledby=\"clip-button-1 clip-step-1\"");
        assertThat(page).as("the button's words, with the clip's length").contains(">Watch this step, 50 seconds<");
    }

    /** A listed clip whose video is not on this computer leaves no trace on the page. */
    @TestCase("TEST-CONDITION-CONTRACT-11")
    @Test
    void aStepWhoseVideoIsMissingShowsNothing() {
        String page = Learner.get(port, LESSON_ONE);

        assertThat(page).as("the real incident's clip is in the list, and its video is not here")
                .doesNotContain("Real incident").doesNotContain(REAL_INCIDENT);
        assertThat(page).as("one clip on the page").containsOnlyOnce("<video");
    }

    /** A lesson that no clip names shows no trace of one. */
    @TestCase("TEST-CONDITION-CONTRACT-11")
    @Test
    void aLessonWithNoClipShowsNothing() {
        String page = Learner.get(port, LESSON_TWO);

        assertThat(page).as("control: the lesson's page").contains("class=\"claim-text\"");
        assertThat(page).as("no part of a clip").doesNotContain("<video").doesNotContain("clip-box")
                .doesNotContain("Watch this step");
    }

    /** The page loads no clip until the learner asks for it, and starts none by itself. */
    @TestCase("TEST-CONDITION-FRONTEND-20")
    @Test
    void nothingPlaysByItself() {
        String page = Learner.get(port, LESSON_ONE);

        assertThat(page).as("the video waits for the learner").contains("preload=\"none\"").doesNotContain("autoplay");
    }

    /** The player shows the captions from the start. */
    @TestCase("TEST-CONDITION-FRONTEND-20")
    @Test
    void thePlayerShowsTheCaptions() {
        String page = Learner.get(port, LESSON_ONE);

        assertThat(page).as("the captions, on by default").containsPattern(
                "<track kind=\"captions\" srclang=\"en\" default[^>]* src=\"" + ADDRESS + THEORY + "\\.vtt\"");
    }

    /** The words of the clip are on the page, for a learner who reads. */
    @TestCase("TEST-CONDITION-FRONTEND-20")
    @Test
    void theWordsOfTheClipAreOnThePage() {
        String page = Learner.get(port, LESSON_ONE);

        assertThat(page).as("the button for the words").contains(">Read the words<");
        assertThat(page).as("the captions' words, without their times")
                .contains("<p>A good question has a wrong answer.</p>");
    }

    /** The video is served as the type a browser plays. */
    @TestCase("SECURITY-30")
    @Test
    void theVideoIsServed() throws IOException {
        RawHttp.Response video = new RawHttp(port).send("GET", ADDRESS + THEORY + ".mp4");

        assertThat(video.status()).as("GET the theory's video").isEqualTo(200);
        assertThat(video.header("Content-Type")).as("its type").isEqualTo("video/mp4");
        assertThat(video.bodyText()).as("its bytes").isEqualTo(VIDEO);
    }

    /** A browser that asks for a part of the video gets that part, so a learner can move in the clip. */
    @Test
    void aPartOfTheVideoIsServed() throws IOException {
        RawHttp.Response part = new RawHttp(port).send("GET", ADDRESS + THEORY + ".mp4", "Range: bytes=4-8");

        assertThat(part.status()).as("a part of the file").isEqualTo(206);
        assertThat(part.bodyText()).as("bytes 4 to 8").isEqualTo("bytes");
    }

    /** The captions are served as the type a browser reads. */
    @Test
    void theCaptionsAreServed() throws IOException {
        RawHttp.Response captions = new RawHttp(port).send("GET", ADDRESS + THEORY + ".vtt");

        assertThat(captions.status()).as("GET the theory's captions").isEqualTo(200);
        assertThat(captions.header("Content-Type")).as("their type").startsWith("text/vtt");
        assertThat(captions.bodyText()).as("the captions file as it is").isEqualTo(CAPTIONS);
    }

    /** Only the address of a listed clip that can play is served: no other name, and no way up the folders. */
    @TestCase("SECURITY-30")
    @Test
    void noOtherAddressIsServed() throws IOException {
        Files.writeString(videos.resolve("rest-assured").resolve("private.mp4"), "not a clip");
        RawHttp http = new RawHttp(port);

        for (String address : List.of(ADDRESS + "private.mp4", ADDRESS + REAL_INCIDENT + ".mp4",
                "/clips/other-course/" + THEORY + ".mp4", ADDRESS + "..%2Frest-assured%2F" + THEORY + ".mp4",
                ADDRESS + "../../events.jsonl", ADDRESS + "clips.yaml", ADDRESS + "private.vtt",
                "/clips/other-course/" + THEORY + ".vtt")) {
            assertThat(http.send("GET", address).status()).as("GET %s", address).isIn(400, 404);
        }
    }

    /** A page of another site gets no clip. */
    @TestCase("SECURITY-02")
    @Test
    void aForeignHostGetsNoClip() throws IOException {
        RawHttp http = new RawHttp(port);

        for (String ending : List.of(".mp4", ".vtt")) {
            RawHttp.Response refused = http.sendExact("GET", ADDRESS + THEORY + ending, null,
                    "Host: attacker.example:" + port);

            assertThat(refused.status()).as("GET a clip's %s file with a foreign Host", ending).isEqualTo(403);
        }
    }

    private static void makeTheClone() throws IOException {
        Files.createDirectories(clone.resolve(".mvn"));
        Path lessons = Files.createDirectories(clone.resolve(LESSONS));
        for (String lesson : List.of("01-first-request.md", "02-response-bodies.md")) {
            Files.copy(RepoRoot.find().resolve(LESSONS).resolve(lesson), lessons.resolve(lesson));
        }
        Path clips = Files.createDirectories(lessons.resolve("clips"));
        Files.writeString(clips.resolve(THEORY + ".vtt"), CAPTIONS);
        Files.writeString(clips.resolve(REAL_INCIDENT + ".vtt"), CAPTIONS);
        Files.writeString(clips.resolve("clips.yaml"),
                "clips:\n" + entry("theory-1", 50) + entry("real-incident-1", 40));
    }

    private static String entry(String step, int seconds) {
        return """
                  - item: rest-assured/01-first-request/%s
                    version: 1
                    seconds: %d
                    bytes: %d
                    sha256: "%s"
                    release: clips-2027-01-04
                """.formatted(step, seconds, VIDEO.length(), sha256());
    }

    private static String sha256() {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(VIDEO.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }
}
