package academy.server.clip;

import academy.core.redact.Redactor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The download of the course videos. It starts only when the learner asks for it, runs beside the pages, and fetches
 * the listed videos that are not here yet, one after the other. A video that does not arrive costs only its own clip.
 */
public final class ClipDownload {

    private static final Logger LOG = LoggerFactory.getLogger(ClipDownload.class);
    private static final Redactor REDACTOR = Redactor.forCurrentUser();

    private final ClipList clips;
    private final ClipFolder folder;
    private final ClipFetcher fetcher;
    private final Executor background;
    private final AtomicBoolean running = new AtomicBoolean();
    // Whether the newest try left a video out.
    private volatile boolean failed;

    ClipDownload(ClipList clips, ClipFolder folder, ClipFetcher fetcher, Executor background) {
        this.clips = clips;
        this.folder = folder;
        this.fetcher = fetcher;
        this.background = background;
    }

    /** Remembers that the learner was asked, and starts the download when the answer is yes. */
    public void answer(boolean wanted) { // the learner's one box, ticked or not; both answers are remembered
        try {
            for (String course : courses()) {
                fetcher.rememberTheAnswer(course);
            }
        } catch (IOException unwritable) { // the answer still counts now; a page only asks once more later
            warn("Kalinka: cannot remember the answer about the course videos: " + unwritable.getMessage());
        }
        if (wanted && running.compareAndSet(false, true)) {
            background.execute(this::fetchTheMissing);
        }
    }

    /** Where the download stands now. */
    public DownloadState state() {
        // Read before the files: a download that ends in between shows as running once more, never as failed.
        boolean stillRunning = running.get();
        List<Clip> missing = missing();
        int listed = clips.clips().size();
        return new DownloadState(stage(stillRunning, missing.isEmpty()), listed - missing.size(), listed,
                missing.stream().mapToLong(Clip::bytes).sum());
    }

    private DownloadStage stage(boolean stillRunning, boolean complete) {
        if (stillRunning) {
            return DownloadStage.RUNNING;
        }
        if (complete) {
            return DownloadStage.COMPLETE;
        }
        if (failed) {
            return DownloadStage.FAILED;
        }
        return courses().stream().allMatch(folder::answered) ? DownloadStage.WAITING : DownloadStage.UNASKED;
    }

    private void fetchTheMissing() {
        failed = false;
        try {
            List<Clip> missing = missing();
            fetcher.requireRoomFor(missing.stream().mapToLong(Clip::bytes).sum());
            missing.forEach(this::fetch);
        } catch (IOException noRoom) {
            failed = true;
            warn("Kalinka: no course video was fetched: " + noRoom.getMessage());
        } finally {
            running.set(false);
        }
    }

    private void fetch(Clip clip) {
        try {
            fetcher.fetch(clip);
        } catch (IOException notFetched) {
            failed = true;
            warn("Kalinka: the video " + clip.videoName() + " did not arrive: " + notFetched.getMessage());
        }
    }

    private List<String> courses() {
        return clips.clips().stream().map(Clip::course).distinct().toList();
    }

    private List<Clip> missing() {
        return clips.clips().stream().filter(clip -> folder.video(clip).isEmpty()).toList();
    }

    // A message can name a file; the user's home part becomes "~".
    private static void warn(String warning) {
        LOG.warn("{}", REDACTOR.redact(warning));
    }
}
