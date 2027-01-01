package academy.server.diagnose;

import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** A link that leads out of an allowed folder never brings a file into the bundle, and the skip is named. */
class BundleRootsTest {

    static final String OUTSIDE_SECRET = "outside-secret-7Q";

    @TempDir
    Path folder;

    BundleFixture fixture;
    Path outside;

    @BeforeEach
    void layout() throws IOException {
        fixture = new BundleFixture(folder);
        outside = Files.createDirectories(fixture.userHome.resolve("outside"));
    }

    @Test
    @TestCase("SECURITY-22")
    void aLogsFolderThatLeadsOutOfTheHomeIsSkippedAndNamed() throws Exception {
        fixture.write(outside.resolve("kalinka.log"), OUTSIDE_SECRET);
        Links.toFolder(fixture.home.resolve("logs"), outside);

        int exit = fixture.command(Optional.empty()).run(List.of());

        assertThat(exit).isZero();
        assertThat(fixture.console).contains(BundleContents.SKIPPED_OUTSIDE + "logs/kalinka.log");
        assertNothingFromOutside(BundleFixture.SETUP_NAME);
    }

    @Test
    @TestCase("SECURITY-22")
    void aTargetFolderThatLeadsOutOfTheCloneIsSkippedAndNamed() throws Exception {
        fixture.write(outside.resolve("academy-build.log"), OUTSIDE_SECRET);
        Links.toFolder(fixture.clone.resolve("target"), outside);

        int exit = fixture.command(Optional.empty()).run(List.of());

        assertThat(exit).isZero();
        assertThat(fixture.console).contains(BundleContents.SKIPPED_OUTSIDE + "launcher/academy-build.log");
        assertNothingFromOutside(BundleFixture.SETUP_NAME);
    }

    @Test
    @TestCase("SECURITY-22")
    void anExerciseFolderThatLeadsOutOfTheCourseAddsNothing() throws Exception {
        fixture.write(outside.resolve("Secret.java"), "class Secret { String value = \"" + OUTSIDE_SECRET + "\"; }");
        Links.toFolder(fixture.tests.resolve("linked"), outside);

        int exit = fixture.command(Optional.of("y")).run(List.of(BundleKind.GRADE_FLAG));

        assertThat(exit).isZero();
        assertNothingFromOutside(BundleFixture.GRADE_NAME);
    }

    @Test
    @TestCase("SECURITY-22")
    void aLogFileThatLinksOutOfTheHomeIsSkippedAndNamed() throws Exception {
        Path secret = fixture.write(outside.resolve("secret.txt"), OUTSIDE_SECRET);
        Files.createDirectories(fixture.home.resolve("logs"));
        Links.toFile(fixture.home.resolve("logs").resolve("kalinka.1.log"), secret);

        int exit = fixture.command(Optional.empty()).run(List.of());

        assertThat(exit).isZero();
        assertThat(fixture.console).contains(BundleContents.SKIPPED_OUTSIDE + "logs/kalinka.1.log");
        assertNothingFromOutside(BundleFixture.SETUP_NAME);
    }

    private void assertNothingFromOutside(String bundle) throws IOException {
        Map<String, String> entries = fixture.zip(bundle + ".zip");
        assertThat(entries.values()).as("bundle files").noneMatch(text -> text.contains(OUTSIDE_SECRET));
        assertThat(entries.keySet()).as("bundle names").noneMatch(name -> name.contains("Secret"));
    }
}
