package academy.server.page;

import academy.server.Learner;
import academy.server.RawHttp;
import academy.server.clip.Clip;
import academy.server.clip.LocalReleases;
import academy.server.clip.LocalReleasesSeam;
import academy.testkit.RepoRoot;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The course videos on the pages, from the question on Today to a clip that plays (screen contract spec
 * TEST-CONDITION-JOBS-04 and TEST-CONDITION-JOBS-08). The server runs on a copy of lesson 01 with one clip, and a
 * server on this computer plays GitHub, so this test never goes online.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(LocalReleasesSeam.class)
class CourseVideosTest {

    private static final Path LESSONS = Path.of("courses", "api-rest-assured", "lessons");
    private static final String LESSON = "/lessons/rest-assured/01-first-request";
    private static final byte[] VIDEO = "the bytes of a clip".getBytes(StandardCharsets.UTF_8);
    private static final Clip CLIP = LocalReleases.clip("theory-1", VIDEO);
    private static final String NAME = "01-first-request-theory-1-v1";
    private static final String QUESTION = "Download the course videos (1 MB)";
    private static final String OFFER = "Get the course videos (1 MB)";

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
        Files.writeString(Files.createDirectories(videos.resolve("rest-assured")).resolve("unfinished-1.tmp"), "half");
        registry.add("academy.home", () -> home.toString());
        registry.add("academy.repository", () -> clone.toString());
        registry.add("academy.clips.folder", () -> videos.toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    LocalReleases releases;

    @BeforeEach
    void nobodyWasAskedYet() throws IOException {
        Files.deleteIfExists(videos.resolve("rest-assured").resolve("asked"));
        Files.deleteIfExists(videos.resolve("rest-assured").resolve(NAME + ".mp4"));
        releases.forget();
        releases.send(NAME + ".mp4", VIDEO);
    }

    /** Today asks with a ticked box, the size, and what GitHub sees, before anything is fetched. */
    @TestCase("TEST-CONDITION-JOBS-04")
    @Test
    void todayAsksBeforeAnythingIsFetched() {
        String today = Learner.get(port, "/today");

        assertThat(today).as("the question, with the size").contains(QUESTION);
        assertThat(today).as("the box is ticked").containsPattern("<input type=\"checkbox\"[^>]* checked");
        assertThat(today).as("who sees what").contains("so GitHub sees your internet address, as with any download.");
        assertThat(releases.asked()).as("a page that is opened fetches nothing").isEmpty();
    }

    /** With the box left empty nothing is fetched, Today asks no more, and Lessons still offers the videos. */
    @TestCase("TEST-CONDITION-JOBS-04")
    @Test
    void anEmptyBoxFetchesNothingAndIsRemembered() throws IOException {
        RawHttp.Response answer = press("");

        assertThat(answer.bodyText()).as("what takes the question's place").contains("No video was fetched.");
        assertThat(releases.asked()).as("no request").isEmpty();
        assertThat(Learner.get(port, "/today")).as("Today asks once").doesNotContain(QUESTION).doesNotContain(OFFER);
        assertThat(Learner.get(port, "/lessons")).as("Lessons offers them").contains(OFFER);
        assertThat(Learner.get(port, LESSON)).as("a lesson page offers them").contains(OFFER);
    }

    /** With the box ticked the videos come, and the lesson shows its clip. */
    @TestCase("TEST-CONDITION-JOBS-08")
    @Test
    void aTickedBoxFetchesTheVideos() throws IOException, InterruptedException {
        press("wanted=true");

        assertThat(endOfTheDownload()).as("the last word of the download").contains("The videos are here.");
        assertThat(Learner.get(port, LESSON)).as("the lesson's page").contains(">Watch this step, 40 seconds<")
                .doesNotContain(OFFER);
        assertThat(Learner.get(port, "/today")).as("Today has nothing left to say").doesNotContain("class=\"videos-");
    }

    /** When a video does not arrive the page says so and offers another try, which can work. */
    @TestCase("TEST-CONDITION-JOBS-08")
    @Test
    void aFailedDownloadOffersAnotherTry() throws IOException, InterruptedException {
        releases.forget();
        press("wanted=true");
        String failed = endOfTheDownload();
        releases.send(NAME + ".mp4", VIDEO);
        press("wanted=true");

        assertThat(failed).as("the plain line").contains("Not every video arrived: 0 of 1 are here.");
        assertThat(failed).as("the button").contains(">Try again<");
        assertThat(endOfTheDownload()).as("after the second try").contains("The videos are here.");
    }

    /** While a page is still right the server sends it no content, so nothing on it is read out again. */
    @TestCase("TEST-CONDITION-JOBS-08")
    @Test
    void aPageThatIsStillRightGetsNoContent() throws IOException, InterruptedException {
        releases.hold();
        press("wanted=true");

        RawHttp.Response unchanged = new RawHttp(port).send("GET", "/videos/progress?here=0");
        RawHttp.Response changed = new RawHttp(port).send("GET", "/videos/progress?here=1");
        releases.letGo();
        endOfTheDownload();

        assertThat(unchanged.status()).as("no video more than the page shows").isEqualTo(204);
        assertThat(changed.status()).as("another number than the page shows").isEqualTo(200);
        assertThat(changed.bodyText()).as("the line that takes its place").contains(
                "Getting the videos: 0 of 1 are here.");
    }

    /** A server start removes what a stopped download left half done. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @Test
    void aStartRemovesAnUnfinishedVideo() {
        assertThat(Files.exists(videos.resolve("rest-assured").resolve("unfinished-1.tmp")))
                .as("the file that lay there before the server started").isFalse();
    }

    /** No other site and no request without the page's own header starts a download. */
    @TestCase("SECURITY-02")
    @Test
    void onlyThePageStartsADownload() throws IOException {
        RawHttp http = new RawHttp(port);
        String form = "Content-Type: application/x-www-form-urlencoded";

        assertThat(http.sendExact("POST", "/videos", "wanted=true", "Host: localhost:" + port, form,
                "Origin: http://localhost:" + port).status()).as("without the page's header").isEqualTo(403);
        assertThat(http.sendExact("POST", "/videos", "wanted=true", "Host: localhost:" + port, form,
                "X-Academy-Client: academy-page", "Origin: http://attacker.example").status())
                .as("from another site").isEqualTo(403);
        assertThat(releases.asked()).as("nothing was fetched").isEmpty();
    }

    private RawHttp.Response press(String form) throws IOException {
        RawHttp.Response answer = new RawHttp(port).sendExact("POST", "/videos", form, "Host: localhost:" + port,
                "Content-Type: application/x-www-form-urlencoded", "X-Academy-Client: academy-page",
                "Origin: http://localhost:" + port);
        assertThat(answer.status()).as("control: the server took the answer \"%s\"", form).isEqualTo(200);
        return answer;
    }

    // Asks as the page does, with the number of videos it shows, until the download has ended.
    private String endOfTheDownload() throws IOException, InterruptedException {
        long giveUp = System.nanoTime() + 20_000_000_000L;
        while (System.nanoTime() < giveUp) {
            RawHttp.Response progress = new RawHttp(port).send("GET", "/videos/progress?here=0");
            if (progress.status() == 200 && !progress.bodyText().contains("Getting the videos")) {
                return progress.bodyText();
            }
            Thread.sleep(50);
        }
        throw new AssertionError("the download did not end within 20 seconds");
    }

    private static void makeTheClone() throws IOException {
        Files.createDirectories(clone.resolve(".mvn"));
        Path lessons = Files.createDirectories(clone.resolve(LESSONS));
        Files.copy(RepoRoot.find().resolve(LESSONS).resolve("01-first-request.md"),
                lessons.resolve("01-first-request.md"));
        Path clips = Files.createDirectories(lessons.resolve("clips"));
        Files.writeString(clips.resolve(NAME + ".vtt"),
                "WEBVTT\n\n00:00.000 --> 00:02.000\nA good question has a wrong answer.\n");
        Files.writeString(clips.resolve("clips.yaml"), """
                clips:
                  - item: %s
                    version: 1
                    seconds: %d
                    bytes: %d
                    sha256: "%s"
                    release: %s
                """.formatted(CLIP.item(), CLIP.seconds(), CLIP.bytes(), CLIP.sha256(), LocalReleases.RELEASE));
    }
}
