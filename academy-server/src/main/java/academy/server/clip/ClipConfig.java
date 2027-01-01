package academy.server.clip;

import academy.core.redact.Redactor;
import academy.server.catalog.LessonCatalog;
import academy.server.ide.CourseFolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.nio.file.Path;

/** The clip beans: the list from the clone the server runs in, the folder of the video files, and their download. */
@Configuration(proxyBeanMethods = false)
class ClipConfig {

    private static final Logger LOG = LoggerFactory.getLogger(ClipConfig.class);
    private static final Redactor REDACTOR = Redactor.forCurrentUser();

    /** The clips of every course; one that breaks a rule of the list is left out with a warning. */
    @Bean
    ClipList clipList(LessonCatalog catalog, CourseFolder courseFolder) {
        return ClipList.read(catalog, courseFolder::folderOf, ClipConfig::warn);
    }

    /** The folder of the video files, beside the profiles: they are course files, not a learner's progress. */
    @Bean
    ClipFolder clipFolder(@Value("${academy.clips.folder:${user.home}/.kalinka/clips}") String folder) {
        return new ClipFolder(Path.of(folder));
    }

    /** The one class that goes online; what a stopped server left half done is removed first. */
    @Bean
    ClipFetcher clipFetcher(@Value("${academy.clips.folder:${user.home}/.kalinka/clips}") String folder) {
        ClipFetcher fetcher = ClipFetcher.ofGitHub(Path.of(folder));
        try {
            fetcher.removeUnfinished();
        } catch (IOException unremovable) { // no page shows such a file, and the next start tries again
            warn("Kalinka: cannot remove an unfinished video: " + unremovable.getMessage());
        }
        return fetcher;
    }

    /** The download, on a thread of its own, so no page waits for it and it never holds up a stop. */
    @Bean
    ClipDownload clipDownload(ClipList clips, ClipFolder folder, ClipFetcher fetcher) {
        return new ClipDownload(clips, folder, fetcher, Thread.ofVirtual().name("academy-clips")::start);
    }

    // A warning names the list's file; the user's home part becomes "~".
    private static void warn(String warning) {
        LOG.warn("{}", REDACTOR.redact(warning));
    }
}
