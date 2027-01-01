package academy.server.diagnose;

import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** A file that cannot be read stops the whole command: one line, exit 1, no zip and no temporary file left. */
class FailClosedTest {

    @TempDir
    Path folder;

    BundleFixture fixture;

    @BeforeEach
    void layout() throws IOException {
        fixture = new BundleFixture(folder);
        fixture.write(fixture.home.resolve("logs").resolve("kalinka.log"), fixture.revealingLine());
    }

    @Test
    @TestCase("SECURITY-25")
    void aLogFileThatCannotBeReadLeavesNoZip() throws IOException {
        Files.createDirectories(fixture.home.resolve("logs").resolve("kalinka.1.log"));

        int exit = fixture.command(Optional.empty()).run(List.of());

        assertThat(exit).isEqualTo(DiagnoseCommand.EXIT_FAILED);
        assertThat(fixture.console).singleElement().asString()
                .startsWith("Kalinka made no bundle: could not read ~").contains("kalinka.1.log")
                .contains("run the command again");
        assertThat(fixture.filesInDiagnostics()).as("files in diagnostics").isEmpty();
    }

    @Test
    @TestCase("SECURITY-25")
    void aLauncherFileThatCannotBeReadLeavesNoZip() throws IOException {
        Files.createDirectories(fixture.clone.resolve("target").resolve("academy-server.log"));

        int exit = fixture.command(Optional.of("y")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(exit).isEqualTo(DiagnoseCommand.EXIT_FAILED);
        assertThat(fixture.console).last().asString().startsWith("Kalinka made no bundle: could not read");
        assertThat(fixture.filesInDiagnostics()).as("files in diagnostics").isEmpty();
    }

    @Test
    @TestCase("SECURITY-25")
    void aDiagnosticsFolderThatCannotBeMadeLeavesNoZip() throws IOException {
        fixture.write(fixture.diagnostics(), "a file where the folder should be");

        int exit = fixture.command(Optional.empty()).run(List.of());

        assertThat(exit).isEqualTo(DiagnoseCommand.EXIT_FAILED);
        assertThat(fixture.console).singleElement().asString()
                .startsWith("Kalinka made no bundle: could not write the zip in ~")
                .doesNotContain(fixture.userHome.toString());
        assertThat(Files.isRegularFile(fixture.diagnostics()))
                .as("the file where the diagnostics folder should be, left as it was").isTrue();
    }

    @Test
    @TestCase("SECURITY-25")
    void aCloneThatIsGoneStopsTheCommand() throws IOException {
        try (Stream<Path> paths = Files.walk(fixture.clone)) {
            paths.sorted((first, second) -> second.compareTo(first)).forEach(FailClosedTest::delete);
        }

        int exit = fixture.command(Optional.empty()).run(List.of());

        assertThat(exit).isEqualTo(DiagnoseCommand.EXIT_FAILED);
        assertThat(fixture.console).singleElement().asString()
                .startsWith("Kalinka made no bundle: could not find the real path of ~");
        assertThat(fixture.filesInDiagnostics()).as("files in diagnostics").isEmpty();
    }

    private static void delete(Path path) {
        try {
            Files.delete(path);
        } catch (IOException undeletable) {
            throw new IllegalStateException("cannot delete " + path, undeletable);
        }
    }
}
