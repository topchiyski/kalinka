package academy.server.clip;

import java.util.Objects;

/**
 * What a page needs to know about the course videos.
 *
 * @param stage        where the download stands
 * @param here         how many listed videos are on this computer and checked
 * @param listed       how many videos the clip lists name
 * @param missingBytes how much is still to be fetched
 */
public record DownloadState(DownloadStage stage, int here, int listed, long missingBytes) {

    public DownloadState {
        Objects.requireNonNull(stage, "stage");
    }
}
