package academy.server.page;

import academy.server.clip.Clip;

import java.util.Objects;

/**
 * A clip as a lesson page shows it (TEST-CONDITION-CONTRACT-11). It exists only while its video is ready to play, so
 * the page has no state for a clip that is missing: that step shows nothing.
 *
 * @param stepWords       the message key of the step's name, such as {@code clip.step.theory}
 * @param seconds         how long the clip runs
 * @param videoAddress    the video's address on this server
 * @param captionsAddress the captions' address on this server
 * @param words           the words the clip says, from its captions
 */
record ClipOnPage(String stepWords, int seconds, String videoAddress, String captionsAddress, String words) {

    ClipOnPage {
        Objects.requireNonNull(stepWords, "stepWords");
        Objects.requireNonNull(videoAddress, "videoAddress");
        Objects.requireNonNull(captionsAddress, "captionsAddress");
        Objects.requireNonNull(words, "words");
    }

    /** The page's view of {@code clip}. */
    static ClipOnPage of(Clip clip) {
        return new ClipOnPage("clip.step." + clip.step(), clip.seconds(), clip.videoAddress(),
                clip.captionsAddress(), clip.captions().words());
    }
}
