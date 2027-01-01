package academy.server.clip;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import java.util.stream.Stream;

/**
 * Fetches the video file of a clip from the releases of Kalinka's own repository on GitHub. It is the one class of the
 * server that goes online and the one that writes files, and it writes only in the clip folder. It builds every address
 * itself, follows one redirect at the most, and keeps a file only when its size and its checksum are the ones the clip
 * list states. A request holds nothing about the learner: no name, no cookie, no progress (SECURITY-20, SECURITY-21).
 */
public final class ClipFetcher {

    /** The empty file in a course's clip folder that says its question was answered; without it the page asks again. */
    static final String ASKED = "asked";

    private static final URI RELEASES = URI.create("https://github.com/topchiyski/kalinka/releases/download/");
    // GitHub's own file hosts. The exact one has changed before, and the checksum guards what any of them sends.
    private static final String FILE_HOSTS = ".githubusercontent.com";
    private static final String UNFINISHED = "unfinished-";
    private static final int CONNECT_MILLISECONDS = 10_000;
    private static final int READ_MILLISECONDS = 30_000;
    private static final int PART_BYTES = 65_536;
    private static final List<Integer> REDIRECTS = List.of(301, 302, 303, 307, 308);

    private final Path folder;
    private final URI releases;
    private final Predicate<URI> fileHost;
    private final ToLongFunction<Path> freeBytes;

    /** A fetcher for another place than GitHub, or for a disk of another size, which only a test makes. */
    ClipFetcher(Path folder, URI releases, Predicate<URI> fileHost, ToLongFunction<Path> freeBytes) {
        this.folder = folder;
        this.releases = releases;
        this.fileHost = fileHost;
        this.freeBytes = freeBytes;
    }

    /** The fetcher the server runs with. No setting changes where it looks. */
    static ClipFetcher ofGitHub(Path folder) {
        return new ClipFetcher(folder, RELEASES, ClipFetcher::isGitHubFileHost, path -> path.toFile().getUsableSpace());
    }

    /** The address GitHub's own fetcher asks for first; the tests read it without asking. */
    URI address(Clip clip) {
        return releases.resolve(clip.release() + "/" + clip.videoName());
    }

    /** Whether a redirect to {@code address} is followed: https, a file host of GitHub, and no port or user in it. */
    static boolean isGitHubFileHost(URI address) {
        return "https".equals(address.getScheme()) && address.getHost() != null
                && address.getHost().endsWith(FILE_HOSTS) && address.getPort() == -1
                && address.getUserInfo() == null;
    }

    /** Throws when the disk has less room than {@code bytes}; asked before the first video is. */
    void requireRoomFor(long bytes) throws IOException {
        long free = freeBytes.applyAsLong(Files.createDirectories(folder));
        // A system that cannot tell says 0; then the first write that finds no room ends the download.
        if (free > 0 && free < bytes) {
            throw new IOException("the disk has room for " + free + " bytes, and the videos need " + bytes);
        }
    }

    /** Puts the video of {@code clip} in the clip folder, or throws and leaves nothing under its name. */
    void fetch(Clip clip) throws IOException {
        Path course = Files.createDirectories(folder.resolve(clip.course()));
        Path unfinished = Files.createTempFile(course, UNFINISHED, null);
        try {
            if (!receive(clip, unfinished).equals(clip.sha256())) {
                throw new IOException("its checksum is not the one the clip list states");
            }
            Files.move(unfinished, course.resolve(clip.videoName()), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(unfinished);
        }
    }

    /** Removes what a stopped server left behind in the middle of a file. */
    void removeUnfinished() throws IOException {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> files = Files.find(folder, 2, ClipFetcher::isUnfinished)) {
            for (Path file : files.toList()) {
                Files.deleteIfExists(file);
            }
        }
    }

    /** Remembers that the learner answered the question about the videos of {@code course}, so no page asks again. */
    void rememberTheAnswer(String course) throws IOException {
        Files.write(Files.createDirectories(folder.resolve(course)).resolve(ASKED), new byte[0]);
    }

    // Writes what arrives into the file and gives its checksum; reading stops at the size the clip list states.
    private String receive(Clip clip, Path file) throws IOException {
        MessageDigest checksum = sha256();
        long size = 0;
        try (InputStream video = open(clip); OutputStream content = Files.newOutputStream(file)) {
            byte[] part = new byte[PART_BYTES];
            for (int read = video.read(part); read >= 0; read = video.read(part)) {
                size += read;
                if (size > clip.bytes()) {
                    throw new IOException("it is larger than the clip list states");
                }
                checksum.update(part, 0, read);
                content.write(part, 0, read);
            }
        }
        if (size < clip.bytes()) {
            throw new IOException("only " + size + " of its " + clip.bytes() + " bytes arrived");
        }
        return HexFormat.of().formatHex(checksum.digest());
    }

    private InputStream open(Clip clip) throws IOException {
        HttpURLConnection answer = ask(address(clip));
        if (REDIRECTS.contains(answer.getResponseCode())) {
            URI target = target(answer.getHeaderField("Location"));
            answer.disconnect();
            answer = ask(target);
        }
        if (answer.getResponseCode() != HttpURLConnection.HTTP_OK) {
            throw new IOException("the answer was status " + answer.getResponseCode());
        }
        return answer.getInputStream();
    }

    // The address of a redirect holds GitHub's signature, so no message and no cause names more of it than its host.
    private URI target(String location) throws IOException {
        URI target;
        try {
            target = URI.create(String.valueOf(location));
        } catch (IllegalArgumentException noAddress) {
            throw new IOException("the redirect holds no address");
        }
        if (!fileHost.test(target)) {
            throw new IOException("the redirect leads to " + target.getHost() + ", which is no file host of GitHub");
        }
        return target;
    }

    private static HttpURLConnection ask(URI address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) address.toURL().openConnection();
        // One redirect is followed by hand, after its host was checked.
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(CONNECT_MILLISECONDS);
        connection.setReadTimeout(READ_MILLISECONDS);
        // In place of the default, which names the Java version of the learner's computer.
        connection.setRequestProperty("User-Agent", "Kalinka");
        return connection;
    }

    private static boolean isUnfinished(Path file, BasicFileAttributes attributes) {
        return attributes.isRegularFile() && file.getFileName().toString().startsWith(UNFINISHED);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("every Java runtime has SHA-256", missing);
        }
    }
}
