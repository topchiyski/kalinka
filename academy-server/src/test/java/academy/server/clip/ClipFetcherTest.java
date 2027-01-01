package academy.server.clip;

import academy.testkit.TestCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Fetching one video (screen contract spec TEST-CONDITION-JOBS-05 and TEST-CONDITION-JOBS-06): what is asked for, which
 * redirect is followed, and that nothing but the listed file is ever kept. A server on this computer plays GitHub.
 */
class ClipFetcherTest {

    private static final byte[] VIDEO = "the bytes of a clip".getBytes(StandardCharsets.UTF_8);
    private static final Clip CLIP = LocalReleases.clip("theory-1", VIDEO);
    private static final String NAME = "01-first-request-theory-1-v1.mp4";

    @TempDir
    Path folder;

    private LocalReleases releases;
    private ClipFetcher fetcher;

    @BeforeEach
    void startTheReleases() throws IOException {
        releases = LocalReleases.start();
        fetcher = releases.fetcher(folder);
    }

    @AfterEach
    void stopTheReleases() {
        releases.close();
    }

    /** GitHub answers a release address with one redirect; the video behind it is kept under its listed name. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @Test
    void aVideoIsKeptUnderItsListedName() throws IOException {
        releases.send(NAME, VIDEO);

        fetcher.fetch(CLIP);

        assertThat(filesOfTheCourse()).as("one file, and nothing unfinished").containsExactly(NAME);
        assertThat(new ClipFolder(folder).video(CLIP)).as("the page can play it").isPresent();
    }

    /** A video that comes with no redirect is kept too. */
    @TestCase("TEST-CONDITION-JOBS-06")
    @Test
    void aVideoWithoutARedirectIsKept() throws IOException {
        releases.sendWithoutARedirect(NAME, VIDEO);

        fetcher.fetch(CLIP);

        assertThat(filesOfTheCourse()).as("the video").containsExactly(NAME);
    }

    /** The server asks only this repository's release address on GitHub, over https. */
    @TestCase("SECURITY-20")
    @Test
    void theAddressIsARepositorysReleaseOnGitHub() {
        assertThat(ClipFetcher.ofGitHub(folder).address(CLIP).toString()).as("the address the server asks for")
                .isEqualTo("https://github.com/topchiyski/kalinka/releases/download/clips-2027-01-04/" + NAME);
    }

    /** Only a file host of GitHub is followed: https, no port, no user, and no name that only looks like one. */
    @TestCase("SECURITY-20")
    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource({
        "https://release-assets.githubusercontent.com/file?signature=x, true",
        "https://objects.githubusercontent.com/file,                    true",
        "http://release-assets.githubusercontent.com/file,              false",
        "https://githubusercontent.com.attacker.example/file,           false",
        "https://attackergithubusercontent.com/file,                    false",
        "https://attacker.example/release-assets.githubusercontent.com, false",
        "https://release-assets.githubusercontent.com:8443/file,        false",
        "https://user@release-assets.githubusercontent.com/file,        false",
        "file:///etc/hosts,                                             false",
        "/file,                                                         false"
    })
    void onlyAFileHostOfGitHubIsFollowed(String address, boolean followed) {
        assertThat(ClipFetcher.isGitHubFileHost(URI.create(address))).as("a redirect to %s", address)
                .isEqualTo(followed);
    }

    /** A second redirect is refused. */
    @TestCase("TEST-CONDITION-JOBS-06")
    @Test
    void aSecondRedirectIsRefused() throws IOException {
        releases.redirectAgain(NAME);

        assertThatThrownBy(() -> fetcher.fetch(CLIP)).as("a redirect behind a redirect")
                .isInstanceOf(IOException.class).hasMessageContaining("status 302");

        assertThat(releases.asked()).as("the third address was never asked for").hasSize(2);
        assertThat(filesOfTheCourse()).as("nothing is kept").isEmpty();
    }

    /** A redirect to another host is refused before that host is asked for anything. */
    @TestCase("TEST-CONDITION-JOBS-06")
    @Test
    void aRedirectToAnotherHostIsRefused() throws IOException {
        releases.redirect(NAME, "http://localhost:" + releases.port() + "/files/" + NAME);

        assertThatThrownBy(() -> fetcher.fetch(CLIP)).as("the same computer under a name that is not on the list")
                .isInstanceOf(IOException.class).hasMessageContaining("leads to localhost, which is no file host");

        assertThat(releases.asked()).as("only the first address was asked for").hasSize(1);
        assertThat(filesOfTheCourse()).as("nothing is kept").isEmpty();
    }

    /** GitHub signs the address it redirects to, so what goes wrong there is told without that address. */
    @TestCase("SECURITY-21")
    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "'http://localhost/files/clip.mp4?signature=secret'",
        "'http://127.0.0.1/another place?signature=secret'"
    })
    void aSignedAddressIsNeverTold(String location) {
        releases.redirect(NAME, location);

        assertThatThrownBy(() -> fetcher.fetch(CLIP)).as("Location: %s", location).isInstanceOf(IOException.class)
                .hasNoCause().hasMessageNotContaining("signature");
    }

    /** An answer of the file host that is no video is told without its signed address too. */
    @TestCase("SECURITY-21")
    @Test
    void aFileHostWithoutTheVideoIsToldWithoutItsAddress() {
        releases.redirectToNothing(NAME);

        assertThatThrownBy(() -> fetcher.fetch(CLIP)).as("a signed address that has run out")
                .isInstanceOf(IOException.class).hasNoCause().hasMessage("the answer was status 404");
    }

    /** A redirect that names no address is refused as any other. */
    @TestCase("TEST-CONDITION-JOBS-06")
    @ParameterizedTest
    @CsvSource({"'not an address'", "''"})
    void aRedirectWithoutAnAddressIsRefused(String location) throws IOException {
        releases.redirect(NAME, location);

        assertThatThrownBy(() -> fetcher.fetch(CLIP)).as("Location: %s", location).isInstanceOf(IOException.class);

        assertThat(filesOfTheCourse()).as("nothing is kept").isEmpty();
    }

    /** A video that is not the listed one is never kept, whichever way it differs. */
    @TestCase("SECURITY-14")
    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "cut short,     the bytes of a cli,         bytes arrived",
        "too large,     the bytes of a clip and on, larger",
        "another video, the bytes of a clap,        checksum"
    })
    void aVideoThatIsNotTheListedOneIsNotKept(String fault, String sent, String reason) throws IOException {
        releases.send(NAME, sent.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> fetcher.fetch(CLIP)).as("a video that is %s", fault).isInstanceOf(IOException.class)
                .hasMessageContaining(reason);

        assertThat(filesOfTheCourse()).as("%s: nothing is kept, finished or not", fault).isEmpty();
    }

    /** A video the release does not hold is no video. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @Test
    void aMissingVideoIsNotKept() throws IOException {
        assertThatThrownBy(() -> fetcher.fetch(CLIP)).as("a release without the video")
                .isInstanceOf(IOException.class).hasMessageContaining("status 404");

        assertThat(filesOfTheCourse()).as("the text of the answer is not kept as a video").isEmpty();
    }

    /** A folder that cannot be written, as on a full disk, ends in an error and not in a stopped server. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @Test
    void aFolderThatCannotBeWrittenIsAnError() throws IOException {
        releases.send(NAME, VIDEO);
        Path file = Files.writeString(folder.resolve("a-file"), "no folder");

        assertThatThrownBy(() -> releases.fetcher(file).fetch(CLIP)).as("a clip folder that is a file")
                .isInstanceOf(IOException.class);
    }

    /** Without room for every video none is asked for. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @ParameterizedTest(name = "{0} bytes free for 100")
    @CsvSource({"1", "99"})
    void aDiskWithoutRoomIsAnError(long free) {
        releases.leaveRoomFor(free);

        assertThatThrownBy(() -> fetcher.requireRoomFor(100)).as("%d bytes free for 100", free)
                .isInstanceOf(IOException.class)
                .hasMessageContaining("room for " + free + " bytes, and the videos need 100");
    }

    /** Just enough room is enough, and a system that cannot tell its free space (0) stops nothing. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @ParameterizedTest(name = "{0} bytes free for 100")
    @CsvSource({"100", "0"})
    void aDiskWithRoomIsNoError(long free) {
        releases.leaveRoomFor(free);

        assertThatCode(() -> fetcher.requireRoomFor(100)).as("%d bytes free for 100", free)
                .doesNotThrowAnyException();
    }

    /** The server's own fetcher asks the real disk. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @Test
    void theRealDiskIsAsked() {
        assertThatThrownBy(() -> ClipFetcher.ofGitHub(folder.resolve("new")).requireRoomFor(Long.MAX_VALUE))
                .as("no disk has this much room").isInstanceOf(IOException.class)
                .hasMessageContaining("the disk has room for");
    }

    /** A wrong file under a listed name is replaced by the right one. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @Test
    void aWrongFileIsReplaced() throws IOException {
        Files.writeString(Files.createDirectories(folder.resolve("rest-assured")).resolve(NAME), "a broken video");
        releases.send(NAME, VIDEO);

        fetcher.fetch(CLIP);

        assertThat(new ClipFolder(folder).video(CLIP)).as("the listed video").isPresent();
    }

    /** What a stopped server left half done goes; a finished video stays. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @Test
    void anUnfinishedFileIsRemoved() throws IOException {
        Path course = Files.createDirectories(folder.resolve("rest-assured"));
        Files.writeString(course.resolve("unfinished-123.tmp"), "half a video");
        Files.write(course.resolve(NAME), VIDEO);

        fetcher.removeUnfinished();

        assertThat(filesOfTheCourse()).as("only the finished video").containsExactly(NAME);
    }

    /** With no clip folder there is nothing to remove, and none is made. */
    @Test
    void aMissingFolderIsNotMade() throws IOException {
        Path missing = folder.resolve("never-made");

        releases.fetcher(missing).removeUnfinished();

        assertThat(Files.exists(missing)).as("a server start makes no folder").isFalse();
    }

    /** The request says nothing about the learner: no query of Kalinka's own, no cookie, and one plain name. */
    @TestCase("SECURITY-21")
    @Test
    void aRequestSaysNothingAboutTheLearner() throws IOException {
        releases.send(NAME, VIDEO);

        fetcher.fetch(CLIP);

        String host = "127.0.0.1:" + releases.port();
        assertThat(releases.asked().getFirst()).as("the first address, with no query").isEqualTo(
                "/releases/clips-2027-01-04/" + NAME);
        assertThat(releases.headers().stream().distinct().toList()).as("every header line of both requests")
                .containsExactly("Accept: */*", "Connection: keep-alive", "Host: " + host, "User-agent: Kalinka");
    }

    private List<String> filesOfTheCourse() throws IOException {
        Path course = folder.resolve("rest-assured");
        if (!Files.isDirectory(course)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(course)) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }
}
