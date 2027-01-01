package academy.server.ide;

import academy.server.catalog.CatalogConfig;
import academy.server.diagnose.RepositoryProperty;
import academy.testkit.TestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The diagnose command reads academy.repository exactly as the course folder lookup does, for every set value. */
class RepositoryPropertyTest {

    @TempDir
    Path folder;

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-26")
    void aSetValueGivesTheSameStartAsTheCourseFolderLookup() {
        for (String value : List.of(folder.toString(), " " + folder + " ", folder.resolve("courses").toString(),
                "relative/clone")) {
            MockEnvironment environment = new MockEnvironment().withProperty(CatalogConfig.REPOSITORY, value);

            assertThat(RepositoryProperty.start(value)).as("value \"%s\"", value)
                    .contains(CourseFolder.start(environment));
        }
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-26")
    void whereTheLookupFallsBackToTheWorkingFolderTheCommandHasNoStart() {
        for (String value : List.of("", "  ", "bad\u0000path")) {
            MockEnvironment environment = new MockEnvironment().withProperty(CatalogConfig.REPOSITORY, value);

            assertThat(CourseFolder.start(environment)).isEqualTo(Path.of(System.getProperty("user.dir")));
            assertThat(RepositoryProperty.start(value)).as("value \"%s\"", value).isEmpty();
        }
        assertThat(RepositoryProperty.start(null)).isEmpty();
    }
}
