package academy.server.diagnose;

import academy.testkit.TestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A file is read from the real path that was checked; a link swapped in after the check is never followed. */
class RealPathReadTest {

    @TempDir
    Path folder;

    BundleFixture fixture;
    Path logs;
    AllowedRoot root;

    @BeforeEach
    void layout() throws IOException {
        fixture = new BundleFixture(folder);
        logs = Files.createDirectories(fixture.home.resolve("logs"));
        root = AllowedRoot.under(fixture.home, fixture.masker(), "logs");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-24")
    void aFolderSwappedForALinkAfterTheCheckIsNotRead() throws Exception {
        fixture.write(logs.resolve("kalinka.log"), "inside");
        Path outside = Files.createDirectories(fixture.userHome.resolve("outside"));
        fixture.write(outside.resolve("kalinka.log"), "outside secret");
        Path real = root.realPathOf(logs.resolve("kalinka.log")).orElseThrow();

        Files.move(logs, fixture.home.resolve("logs-before"));
        Links.toFolder(logs, outside);

        assertThatThrownBy(() -> root.read(real, Long.MAX_VALUE)).isInstanceOf(BundleFailed.class)
                .hasMessageContaining("changed while the bundle was made").hasMessageNotContaining("outside secret");
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-24")
    void aLinkInsideTheRootIsReadFromItsTarget() throws Exception {
        Path target = Files.createDirectories(logs.resolve("rolled"));
        fixture.write(target.resolve("kalinka.log"), "rolled line");
        Links.toFolder(logs.resolve("linked"), target);

        Path real = root.realPathOf(logs.resolve("linked").resolve("kalinka.log")).orElseThrow();

        assertThat(real).isEqualTo(target.resolve("kalinka.log").toRealPath());
        assertThat(root.read(real, Long.MAX_VALUE)).isEqualTo(new AllowedRoot.FileText("rolled line", false));
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-24")
    void aFileOutsideTheRootHasNoRealPathInIt() throws IOException {
        Path elsewhere = fixture.write(fixture.home.resolve("events.jsonl"), "{}");

        assertThat(root.realPathOf(elsewhere)).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-DIAGNOSTICS-24")
    void onlyTheLastPartOfALongFileIsReadAndMarkedCut() throws IOException {
        Path file = fixture.write(logs.resolve("kalinka.log"), "0123456789");
        Path real = root.realPathOf(file).orElseThrow();

        assertThat(root.read(real, 4)).isEqualTo(new AllowedRoot.FileText("6789", true));
        assertThat(root.read(real, 10)).isEqualTo(new AllowedRoot.FileText("0123456789", false));
        assertThat(root.size(real)).isEqualTo(10);
    }
}
