package academy.server.clip;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The folder on the learner's computer that holds the video files of the clips, which the fetcher fills. This class
 * only reads, and it gives a file only when its size and its checksum are the ones the clip list states, so a cut or
 * changed file never reaches a page.
 */
public final class ClipFolder {

    private static final Logger LOG = LoggerFactory.getLogger(ClipFolder.class);

    private final Path folder;
    // The checked files by name, each with the time it was last changed: a file that did not change is read once.
    private final Map<String, FileTime> checked = new ConcurrentHashMap<>();

    ClipFolder(Path folder) {
        this.folder = folder;
    }

    /** The video file of {@code clip}, or empty when it is not there or is not the file the list states. */
    public Optional<Resource> video(Clip clip) {
        Path file = folder.resolve(clip.course()).resolve(clip.videoName());
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) != clip.bytes()) {
                return Optional.empty();
            }
            FileTime changed = Files.getLastModifiedTime(file);
            if (!changed.equals(checked.get(file.toString()))) {
                if (!sha256(file).equals(clip.sha256())) {
                    LOG.warn("Kalinka: the clip {} is not the file its list states, so no page shows it",
                            clip.videoName());
                    return Optional.empty();
                }
                checked.put(file.toString(), changed);
            }
            return Optional.of(new FileSystemResource(file));
        } catch (IOException unreadable) {
            LOG.warn("Kalinka: cannot read the clip {} ({}), so no page shows it", clip.videoName(),
                    unreadable.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** Whether the learner answered the question about the videos of {@code course}. */
    boolean answered(String course) {
        return Files.exists(folder.resolve(course).resolve(ClipFetcher.ASKED));
    }

    private static String sha256(Path file) throws IOException {
        try (DigestInputStream content = new DigestInputStream(Files.newInputStream(file),
                MessageDigest.getInstance("SHA-256"))) {
            content.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(content.getMessageDigest().digest());
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("every Java runtime has SHA-256", missing);
        }
    }
}
