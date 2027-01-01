package academy.server.clip;

import java.util.Objects;

/**
 * One clip of a lesson, as the course's clip list states it. A fixed clip is a new version with a new name, so a file
 * that is already on the learner's computer is never overwritten.
 *
 * @param item     the lesson's item the clip shows, such as {@code rest-assured/01-first-request/theory-1}
 * @param step     the type of that item: {@code real-incident}, {@code theory} or {@code example}
 * @param version  the clip's version, counted from 1
 * @param seconds  how long the clip runs
 * @param bytes    the exact size of its video file
 * @param sha256   the checksum of its video file, in lower-case hexadecimal
 * @param release  the tag of the release on GitHub that holds its video file
 * @param captions its captions, read with the list
 */
public record Clip(String item, String step, int version, int seconds, long bytes, String sha256, String release,
                   Captions captions) {

    static final String CAPTIONS = ".vtt";
    private static final String VIDEO = ".mp4";

    public Clip {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(step, "step");
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(release, "release");
        Objects.requireNonNull(captions, "captions");
    }

    /** The course the clip belongs to: the first part of its item. */
    String course() {
        return item.substring(0, item.indexOf('/'));
    }

    /** The name of its video file. */
    String videoName() {
        return name(item, version) + VIDEO;
    }

    /** The address the lesson page plays the video from. */
    public String videoAddress() {
        return address(VIDEO);
    }

    /** The address the lesson page reads the captions from. */
    public String captionsAddress() {
        return address(CAPTIONS);
    }

    /** The name both files of a clip start with: its lesson, its item and its version. */
    static String name(String item, int version) {
        return item.substring(item.indexOf('/') + 1).replace('/', '-') + "-v" + version;
    }

    private String address(String ending) {
        return "/clips/" + course() + "/" + name(item, version) + ending;
    }
}
