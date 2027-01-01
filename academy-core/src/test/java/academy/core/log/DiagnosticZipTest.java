package academy.core.log;

import academy.core.home.AcademyHome;
import academy.core.log.DiagnosticZip.Entry;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A bundle is one zip in the home's diagnostics folder, written all or nothing, never over another file. */
class DiagnosticZipTest {

    static final String NAME = "kalinka-setup-20261216-063938";

    @TempDir
    Path homeFolder;

    AcademyHome home() {
        return new AcademyHome(homeFolder, AcademyHome.Source.SYSTEM_PROPERTY);
    }

    @Test
    @TestCase("SECURITY-26")
    void theEntriesSitUnderOneTopFolderNamedLikeTheZip() throws IOException {
        Path zip = DiagnosticZip.write(home(), NAME,
                List.of(new Entry("environment.txt", "Java 25"), new Entry("logs/kalinka.log", "a line")));

        assertThat(zip).isEqualTo(homeFolder.resolve("diagnostics").resolve(NAME + ".zip"));
        assertThat(entries(zip)).containsExactly(Map.entry(NAME + "/environment.txt", "Java 25"),
                Map.entry(NAME + "/logs/kalinka.log", "a line"));
    }

    @Test
    @TestCase("SECURITY-26")
    void aSecondBundleWithTheSameNameGetsTheNextNumberAndTheFirstStays() throws IOException {
        Path first = DiagnosticZip.write(home(), NAME, List.of(new Entry("first.txt", "first")));

        Path second = DiagnosticZip.write(home(), NAME, List.of(new Entry("second.txt", "second")));

        assertThat(second).isEqualTo(homeFolder.resolve("diagnostics").resolve(NAME + "-2.zip"));
        assertThat(entries(first)).containsOnlyKeys(NAME + "/first.txt");
        assertThat(entries(second)).containsOnlyKeys(NAME + "/second.txt");
    }

    @Test
    @TestCase("SECURITY-26")
    void whenEveryNameIsTakenNothingIsReplacedAndNoTemporaryFileStays() throws IOException {
        Path folder = Files.createDirectories(homeFolder.resolve("diagnostics"));
        Files.writeString(folder.resolve(NAME + ".zip"), "an older bundle");
        for (int number = 2; number <= 100; number++) {
            Files.writeString(folder.resolve(NAME + "-" + number + ".zip"), "an older bundle");
        }

        assertThatThrownBy(() -> DiagnosticZip.write(home(), NAME, List.of(new Entry("one.txt", "one"))))
                .isInstanceOf(FileAlreadyExistsException.class).hasMessageContaining("move the old bundles away");
        assertThat(Files.readString(folder.resolve(NAME + ".zip"))).isEqualTo("an older bundle");
        assertThat(filesIn(folder)).as("files in diagnostics").hasSize(100).noneMatch(name -> name.endsWith(".part"));
    }

    @Test
    @TestCase("SECURITY-25")
    void aFailureHalfwayLeavesNoZipAndNoTemporaryFile() {
        List<Entry> twice = List.of(new Entry("same.txt", "one"), new Entry("same.txt", "two"));

        assertThatThrownBy(() -> DiagnosticZip.write(home(), NAME, twice)).isInstanceOf(ZipException.class);
        assertThat(filesIn(homeFolder.resolve("diagnostics"))).as("files in diagnostics").isEmpty();
    }

    @Test
    @TestCase("SECURITY-26")
    void anEntryNameThatCouldLeaveTheTopFolderIsRefused() {
        for (String name : List.of("../outside.txt", "/etc/passwd", "logs/../../x", "C:\\x.txt", "logs\\x.txt", "",
                "logs//x.txt", ".hidden", "logs/")) {
            assertThatThrownBy(() -> new Entry(name, "text")).as("entry name %s", name)
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("relative name");
        }
    }

    @Test
    @TestCase("SECURITY-26")
    void aBundleNameWithAFolderInItIsRefusedBeforeAnythingIsWritten() {
        assertThatThrownBy(() -> DiagnosticZip.write(home(), "../kalinka", List.of()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("plain name");
        assertThat(homeFolder.resolve("diagnostics")).doesNotExist();
    }

    private static Map<String, String> entries(Path zip) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        try (InputStream file = Files.newInputStream(zip); ZipInputStream in = new ZipInputStream(file)) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                entries.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return entries;
    }

    private static List<String> filesIn(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            return new ArrayList<>(files.map(file -> file.getFileName().toString()).toList());
        } catch (IOException unreadable) {
            throw new IllegalStateException("cannot list " + folder, unreadable);
        }
    }
}
