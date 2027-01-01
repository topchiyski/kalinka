package academy.server.page;

import academy.server.clip.DownloadStage;
import academy.server.clip.DownloadState;

/** Picks what a page shows about the course videos, from where their download stands. */
final class VideosModelBuilder {

    private static final long MEGABYTE = 1_000_000;
    private static final String NOTHING = "nothing";
    private static final String OFFER = "offer";

    private VideosModelBuilder() {
    }

    /** Today asks once; after the answer it shows only a download that runs or failed. */
    static VideosModel onToday(DownloadState state) {
        return model(state, switch (state.stage()) {
            case UNASKED -> "question";
            case RUNNING -> "running";
            case FAILED -> "failed";
            case WAITING, COMPLETE -> NOTHING;
        });
    }

    /** Lessons and the lesson pages never ask; they offer the videos for as long as one is missing. */
    static VideosModel onLessons(DownloadState state) {
        return model(state, switch (state.stage()) {
            case UNASKED, WAITING -> OFFER;
            case RUNNING -> "running";
            case FAILED -> "failed";
            case COMPLETE -> NOTHING;
        });
    }

    /** What takes the place of the question or the offer once the learner pressed its button. */
    static VideosModel afterAnAnswer(DownloadState state) {
        return model(state, switch (state.stage()) {
            case UNASKED, WAITING -> "later";
            case RUNNING -> "running";
            case FAILED -> "failed";
            case COMPLETE -> "complete";
        });
    }

    /** Whether a page that shows {@code here} videos and a running download is still right. */
    static boolean isUnchanged(DownloadState state, int here) {
        return state.stage() == DownloadStage.RUNNING && state.here() == here;
    }

    private static VideosModel model(DownloadState state, String part) {
        return new VideosModel(part, state.here(), state.listed(),
                Math.ceilDiv(state.missingBytes(), MEGABYTE));
    }
}
