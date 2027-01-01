package academy.server.clip;

import academy.server.catalog.LessonCatalog;
import academy.testkit.TestCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The download of the course videos, from the learner's answer to the last file (screen contract spec
 * TEST-CONDITION-JOBS-04 and TEST-CONDITION-JOBS-08). A server on this computer plays GitHub, and the background work
 * waits until the test runs it.
 */
class ClipDownloadTest {

    private static final byte[] THEORY = "the theory's video".getBytes(StandardCharsets.UTF_8);
    private static final byte[] EXAMPLE = "the worked example's video".getBytes(StandardCharsets.UTF_8);
    private static final Clip THEORY_CLIP = LocalReleases.clip("theory-1", THEORY);
    private static final Clip EXAMPLE_CLIP = LocalReleases.clip("example-1", EXAMPLE);
    private static final String CAPTIONS = "WEBVTT\n\n00:00.000 --> 00:02.000\nA good question has a wrong answer.\n";
    private static final String LESSON = """
            ---
            id: rest-assured/01-first-request
            course: rest-assured
            order: 1
            title: The status code that lies
            claim: I can tell the right answer from a wrong status code.
            items:
              - { id: rest-assured/01-first-request/theory-1, type: theory }
              - { id: rest-assured/01-first-request/example-1, type: example }
            ---
            """;

    @TempDir
    Path videos;

    @TempDir
    Path clone;

    private final Deque<Runnable> background = new ArrayDeque<>();
    private LocalReleases releases;
    private ClipList clips;
    private ClipDownload download;

    @BeforeEach
    void aCourseWithTwoClips() throws IOException {
        releases = LocalReleases.start();
        clips = listOf(THEORY_CLIP, EXAMPLE_CLIP);
        download = newDownload(clips);
    }

    @AfterEach
    void stopTheReleases() {
        releases.close();
    }

    /** Nothing is fetched and nothing is written before the learner answers. */
    @TestCase("TEST-CONDITION-JOBS-04")
    @Test
    void nothingHappensBeforeAnAnswer() {
        assertThat(download.state()).as("two videos are missing, and nobody was asked").isEqualTo(
                new DownloadState(DownloadStage.UNASKED, 0, 2, THEORY.length + EXAMPLE.length));
        assertThat(releases.asked()).as("no request").isEmpty();
        assertThat(Files.exists(videos.resolve("rest-assured"))).as("no folder and no file").isFalse();
    }

    /** A no fetches nothing, and a later server still knows that the learner was asked. */
    @TestCase("TEST-CONDITION-JOBS-04")
    @Test
    void aNoIsRemembered() throws IOException {
        download.answer(false);

        assertThat(background.isEmpty()).as("no background work").isTrue();
        assertThat(download.state().stage()).as("the learner was asked").isEqualTo(DownloadStage.WAITING);
        assertThat(newDownload(clips).state().stage()).as("a server started later").isEqualTo(DownloadStage.WAITING);
        assertThat(Files.size(videos.resolve("rest-assured").resolve("asked"))).as("the file says no more than that")
                .isEqualTo(0L);
    }

    /** With the clip folder deleted, the question comes back. */
    @TestCase("TEST-CONDITION-JOBS-04")
    @Test
    void aDeletedFolderBringsTheQuestionBack() throws IOException {
        download.answer(false);
        Files.delete(videos.resolve("rest-assured").resolve("asked"));
        Files.delete(videos.resolve("rest-assured"));

        assertThat(download.state().stage()).as("nothing is remembered elsewhere").isEqualTo(DownloadStage.UNASKED);
    }

    /** Without room for every missing video none is asked for, and the state says that the download failed. */
    @TestCase("TEST-CONDITION-JOBS-05")
    @Test
    void aDiskWithoutRoomAsksForNothing() {
        sendBoth();
        releases.leaveRoomFor(THEORY.length + EXAMPLE.length - 1);

        download.answer(true);
        runTheBackground();

        assertThat(releases.asked()).as("no request").isEmpty();
        assertThat(download.state().stage()).as("one byte too little").isEqualTo(DownloadStage.FAILED);
    }

    /** A yes answers at once, fetches beside the pages, and ends with every video here. */
    @TestCase("TEST-CONDITION-JOBS-08")
    @Test
    void aYesFetchesEveryVideo() {
        sendBoth();

        download.answer(true);
        DownloadState during = download.state();
        runTheBackground();

        assertThat(during.stage()).as("before the background work ran").isEqualTo(DownloadStage.RUNNING);
        assertThat(download.state()).as("after it").isEqualTo(new DownloadState(DownloadStage.COMPLETE, 2, 2, 0));
    }

    /** A press while the download runs starts no second one. */
    @TestCase("TEST-CONDITION-JOBS-04")
    @Test
    void aSecondPressStartsNoSecondDownload() {
        sendBoth();

        download.answer(true);
        download.answer(true);

        assertThat(background.size()).as("one download for two presses").isEqualTo(1);
    }

    /** Once every video is here, no request is made again. */
    @TestCase("TEST-CONDITION-JOBS-04")
    @Test
    void aCompleteCourseAsksForNothing() {
        sendBoth();
        download.answer(true);
        runTheBackground();
        int before = releases.asked().size();

        download.answer(true);
        runTheBackground();

        assertThat(releases.asked()).as("the requests of the first download, and no more").hasSize(before);
    }

    /** A video that does not arrive costs only its own clip, and the state says that the download failed. */
    @TestCase("TEST-CONDITION-JOBS-08")
    @Test
    void oneMissingVideoCostsOnlyItself() {
        releases.send(EXAMPLE_CLIP.videoName(), EXAMPLE);

        download.answer(true);
        runTheBackground();

        assertThat(download.state()).as("the theory's video was not in the release").isEqualTo(
                new DownloadState(DownloadStage.FAILED, 1, 2, THEORY.length));
    }

    /** A second try fetches only what is still missing. */
    @TestCase("TEST-CONDITION-JOBS-08")
    @Test
    void aSecondTryFetchesTheRest() {
        releases.send(EXAMPLE_CLIP.videoName(), EXAMPLE);
        download.answer(true);
        runTheBackground();
        releases.forget();
        releases.send(THEORY_CLIP.videoName(), THEORY);

        download.answer(true);
        runTheBackground();

        assertThat(download.state().stage()).as("after the second try").isEqualTo(DownloadStage.COMPLETE);
        assertThat(releases.asked()).as("the theory's release address and its file, nothing else").hasSize(2);
    }

    /** A try that brought every video ends the failure before it, also when the clip folder is deleted later. */
    @TestCase("TEST-CONDITION-JOBS-08")
    @Test
    void aFailureEndsWithTheNextTry() throws IOException {
        download.answer(true);
        runTheBackground();
        sendBoth();
        download.answer(true);
        runTheBackground();
        for (String name : List.of(THEORY_CLIP.videoName(), EXAMPLE_CLIP.videoName(), "asked")) {
            Files.delete(videos.resolve("rest-assured").resolve(name));
        }

        assertThat(download.state().stage()).as("nothing failed since, and nobody was asked again")
                .isEqualTo(DownloadStage.UNASKED);
    }

    /** A fixed clip is a new name in the list, so its video is missing until the learner asks for it. */
    @Test
    void aFixedClipIsMissingAgain() throws IOException {
        sendBoth();
        download.answer(true);
        runTheBackground();
        Clip fixed = new Clip(THEORY_CLIP.item(), "theory", 2, 40, 7, THEORY_CLIP.sha256(), LocalReleases.RELEASE,
                new Captions("", ""));

        DownloadState state = newDownload(listOf(fixed, EXAMPLE_CLIP)).state();

        assertThat(state).as("after an update that fixed the theory's clip").isEqualTo(
                new DownloadState(DownloadStage.WAITING, 1, 2, 7));
    }

    /** A course with no clip has nothing to ask about. */
    @Test
    void aCourseWithoutClipsIsComplete() throws IOException {
        assertThat(newDownload(listOf()).state()).as("an empty list").isEqualTo(
                new DownloadState(DownloadStage.COMPLETE, 0, 0, 0));
    }

    /** An answer that cannot be written is no reason to refuse the videos. */
    @Test
    void anAnswerThatCannotBeWrittenStillStartsTheDownload() throws IOException {
        Path file = Files.writeString(videos.resolve("a-file"), "no folder");
        ClipDownload blocked = new ClipDownload(clips, new ClipFolder(file), releases.fetcher(file), background::add);

        blocked.answer(true);
        runTheBackground();

        assertThat(blocked.state().stage()).as("a clip folder that is a file").isEqualTo(DownloadStage.FAILED);
    }

    private ClipDownload newDownload(ClipList list) {
        return new ClipDownload(list, new ClipFolder(videos), releases.fetcher(videos), background::add);
    }

    private void sendBoth() {
        releases.send(THEORY_CLIP.videoName(), THEORY);
        releases.send(EXAMPLE_CLIP.videoName(), EXAMPLE);
    }

    private void runTheBackground() {
        while (!background.isEmpty()) {
            background.remove().run();
        }
    }

    private ClipList listOf(Clip... listed) throws IOException {
        Path lessons = Files.createDirectories(clone.resolve("courses").resolve("api-rest-assured").resolve("lessons"));
        Path folder = Files.createDirectories(lessons.resolve("clips"));
        Files.createDirectories(clone.resolve(".mvn"));
        Files.writeString(lessons.resolve("01-first-request.md"), LESSON);
        StringBuilder list = new StringBuilder("clips:").append(listed.length == 0 ? " []\n" : "\n");
        for (Clip clip : listed) {
            Files.writeString(folder.resolve(Clip.name(clip.item(), clip.version()) + ".vtt"), CAPTIONS);
            list.append("""
                      - item: %s
                        version: %d
                        seconds: %d
                        bytes: %d
                        sha256: "%s"
                        release: %s
                    """.formatted(clip.item(), clip.version(), clip.seconds(), clip.bytes(), clip.sha256(),
                    clip.release()));
        }
        Files.writeString(folder.resolve("clips.yaml"), list);
        List<String> warnings = new ArrayList<>();
        ClipList read = ClipList.read(LessonCatalog.read(clone, warnings::add),
                _ -> Optional.of(lessons.getParent()), warnings::add);
        assertThat(warnings).as("control: the list breaks no rule").isEmpty();
        return read;
    }
}
