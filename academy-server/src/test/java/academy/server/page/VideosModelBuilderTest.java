package academy.server.page;

import academy.server.clip.DownloadStage;
import academy.server.clip.DownloadState;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** What each page shows about the course videos, for every stage of their download. */
class VideosModelBuilderTest {

    /** Today asks once and is quiet after the answer; Lessons never asks; an answer is always answered. */
    @TestCase("TEST-CONDITION-JOBS-08")
    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "UNASKED,  question, offer,   later",
        "WAITING,  nothing,  offer,   later",
        "RUNNING,  running,  running, running",
        "FAILED,   failed,   failed,  failed",
        "COMPLETE, nothing,  nothing, complete"
    })
    void eachStageHasItsPartOnEachPage(String stage, String onToday, String onLessons, String afterAnAnswer) {
        DownloadState state = new DownloadState(DownloadStage.valueOf(stage), 3, 8, 1);

        assertThat(VideosModelBuilder.onToday(state).part()).as("Today").isEqualTo(onToday);
        assertThat(VideosModelBuilder.onLessons(state).part()).as("Lessons and a lesson page").isEqualTo(onLessons);
        assertThat(VideosModelBuilder.afterAnAnswer(state).part()).as("after a press").isEqualTo(afterAnAnswer);
    }

    /** The size is whole megabytes, rounded up, so a page never promises less than what is fetched. */
    @ParameterizedTest(name = "{0} bytes are {1} MB")
    @CsvSource({"0, 0", "1, 1", "1000000, 1", "1000001, 2", "37600000, 38"})
    void theSizeIsRoundedUp(long bytes, long megabytes) {
        DownloadState state = new DownloadState(DownloadStage.UNASKED, 0, 8, bytes);

        assertThat(VideosModelBuilder.onToday(state).megabytes()).as("%s bytes", bytes).isEqualTo(megabytes);
    }

    /** A page asks again only while the download runs, and changes only when another video is here. */
    @Test
    void aPageStaysWhileNothingChanged() {
        DownloadState running = new DownloadState(DownloadStage.RUNNING, 3, 8, 1);
        DownloadState complete = new DownloadState(DownloadStage.COMPLETE, 8, 8, 0);

        assertThat(VideosModelBuilder.isUnchanged(running, 3)).as("running, and still three").isTrue();
        assertThat(VideosModelBuilder.isUnchanged(running, 2)).as("running, and one more is here").isFalse();
        assertThat(VideosModelBuilder.isUnchanged(complete, 8)).as("the download ended").isFalse();
    }
}
