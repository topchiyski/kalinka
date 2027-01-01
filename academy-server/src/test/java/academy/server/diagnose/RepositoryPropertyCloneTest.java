package academy.server.diagnose;

import academy.server.catalog.CatalogConfig;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The clone comes from the launcher's property only: no property, no clone, and never the working folder. */
class RepositoryPropertyCloneTest {

    @TempDir
    Path folder;

    @Test
    @TestCase("SECURITY-29")
    void withoutThePropertyThereIsNoClone() {
        assertThat(RepositoryProperty.clone(new HashMap<String, String>()::get)).isEmpty();
    }

    @Test
    @TestCase("SECURITY-29")
    void aBlankValueOrOneThatIsNotAPathGivesNoClone() {
        assertThat(RepositoryProperty.clone(Map.of(CatalogConfig.REPOSITORY, "  ")::get)).isEmpty();
        assertThat(RepositoryProperty.clone(Map.of(CatalogConfig.REPOSITORY, "bad\u0000path")::get)).isEmpty();
    }

    @Test
    @TestCase("SECURITY-29")
    void theCloneIsTheNearestFolderWithMvnFromThePropertysPathUp() throws IOException {
        Path clone = Files.createDirectories(folder.resolve("kalinka"));
        Files.createDirectories(clone.resolve(".mvn"));
        Path inside = Files.createDirectories(clone.resolve("courses").resolve("api"));

        assertThat(RepositoryProperty.clone(Map.of(CatalogConfig.REPOSITORY, " " + inside + " ")::get))
                .contains(clone.toAbsolutePath().normalize());
    }
}
