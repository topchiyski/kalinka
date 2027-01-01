package academy.server.clip;

import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

/** The folder of the video files gives a file only when it is the one the clip list states (SECURITY-30). */
class ClipFolderTest {

    private static final byte[] VIDEO = "the bytes of a clip".getBytes(StandardCharsets.UTF_8);
    private static final Clip CLIP = new Clip("rest-assured/01-first-request/theory-1", "theory", 1, 50, VIDEO.length,
            sha256(VIDEO), "clips-2027-01-04", new Captions("", ""));

    @TempDir
    Path folder;

    private Path file;

    @BeforeEach
    void theClipsFile() throws IOException {
        file = Files.createDirectories(folder.resolve("rest-assured")).resolve("01-first-request-theory-1-v1.mp4");
    }

    /** The file the list states is given. */
    @TestCase("SECURITY-30")
    @Test
    void theFileTheListStatesIsGiven() throws IOException {
        Files.write(file, VIDEO);

        assertThat(new ClipFolder(folder).video(CLIP)).as("size and checksum are the list's").isPresent();
    }

    /** A clip whose file is not there is not given. */
    @TestCase("SECURITY-30")
    @Test
    void aMissingFileIsNotGiven() {
        assertThat(new ClipFolder(folder).video(CLIP)).as("an empty folder").isEmpty();
    }

    /** A folder that was never made is the same as an empty one. */
    @TestCase("SECURITY-30")
    @Test
    void aMissingFolderGivesNoFile() {
        assertThat(new ClipFolder(folder.resolve("never-made")).video(CLIP)).as("no folder at all").isEmpty();
    }

    /** A file that was cut short is not given. */
    @TestCase("SECURITY-30")
    @Test
    void aFileOfAnotherSizeIsNotGiven() throws IOException {
        Files.write(file, new byte[] {1, 2, 3});

        assertThat(new ClipFolder(folder).video(CLIP)).as("three bytes of the clip").isEmpty();
    }

    /** A file of the right size with other content is not given. */
    @TestCase("SECURITY-30")
    @Test
    void aFileOfAnotherContentIsNotGiven() throws IOException {
        Files.write(file, "the bytes of a clap".getBytes(StandardCharsets.UTF_8));

        assertThat(Files.size(file)).as("control: the size is the list's").isEqualTo(CLIP.bytes());
        assertThat(new ClipFolder(folder).video(CLIP)).as("one letter differs").isEmpty();
    }

    /** A file that is changed after it was given once is checked again. */
    @TestCase("SECURITY-30")
    @Test
    void aFileThatChangedIsCheckedAgain() throws IOException {
        ClipFolder clips = new ClipFolder(folder);
        Files.write(file, VIDEO);
        Files.setLastModifiedTime(file, FileTime.fromMillis(1_000_000));
        assertThat(clips.video(CLIP)).as("control: the right file is given").isPresent();

        Files.write(file, "the bytes of a clap".getBytes(StandardCharsets.UTF_8));

        assertThat(clips.video(CLIP)).as("the same name and size, other content, a later time").isEmpty();
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }
}
