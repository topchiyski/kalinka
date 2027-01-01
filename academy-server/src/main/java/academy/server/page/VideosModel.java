package academy.server.page;

import java.util.Objects;

/**
 * What a page shows about the course videos: one part of the fragment, with its numbers.
 *
 * @param part      the part's name in the fragment, such as {@code question}; {@code nothing} shows no part
 * @param here      how many videos are on this computer
 * @param listed    how many videos the course has
 * @param megabytes how much is still to be fetched, rounded up
 */
record VideosModel(String part, int here, int listed, long megabytes) {

    VideosModel {
        Objects.requireNonNull(part, "part");
    }

    /** Whether the page shows {@code name}. */
    public boolean shows(String name) {
        return part.equals(name);
    }
}
