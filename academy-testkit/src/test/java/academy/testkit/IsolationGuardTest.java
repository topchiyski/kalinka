package academy.testkit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TEST-CONDITION-ISOLATION-01 and TEST-CONDITION-ISOLATION-02
 * (docs/testing/test-design/event-log-and-home.md#isolation-guard).
 */
class IsolationGuardTest {

    @TempDir
    Path repo;

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-01")
    void jsonlInMainResourcesFails() throws Exception {
        trackedRepo("academy-core/src/main/resources/planted.jsonl");

        assertThat(IsolationGuard.check(repo)).containsExactly("TEST-CONDITION-ISOLATION-01: "
                + "tracked event log outside the fixture folders: academy-core/src/main/resources/planted.jsonl");
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-01")
    void jsonlAnywhereElseFails() throws Exception {
        trackedRepo("events.jsonl", "docs/sample.JSONL", "courses/api-rest-assured/src/test/resources/fixtures/x.jsonl");

        assertThat(IsolationGuard.check(repo)).hasSize(3)
                .allMatch(violation -> violation.startsWith(
                        "TEST-CONDITION-ISOLATION-01: tracked event log outside the fixture folders: "));
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-01")
    void jsonlInTheTwoFixtureFoldersPasses() throws Exception {
        trackedRepo("academy-testkit/src/main/resources/fixtures/logs/golden-1000.jsonl",
                "academy-core/src/test/resources/fixtures/mixed-corrupt.jsonl",
                "academy-server/src/test/resources/fixtures/sub/renamed-lessons.jsonl");

        assertThat(IsolationGuard.check(repo)).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-01")
    void exemptionsAreNoWiderThanTheTwoFolders() {
        assertThat(IsolationGuard.inFixtureFolder("academy-testkit/src/main/resources/fixtures/other.jsonl")).isFalse();
        assertThat(IsolationGuard.inFixtureFolder("academy-core/src/main/resources/fixtures/logs/x.jsonl")).isFalse();
        assertThat(IsolationGuard.inFixtureFolder("src/test/resources/fixtures/x.jsonl")).isFalse();
        assertThat(IsolationGuard.inFixtureFolder("a/b/src/test/resources/fixtures/x.jsonl")).isFalse();
        assertThat(IsolationGuard.inFixtureFolder("academy-core/src/test/resources/fixtures-old/x.jsonl")).isFalse();
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-02")
    void localPropertiesAndDataFolderFail() throws Exception {
        trackedRepo("academy.local.properties", "academy-core/academy.local.properties",
                ".kalinka/profiles/default/notes.txt", "docs/.kalinka/x.md", "courses/.KaLinka/y.md");

        assertThat(IsolationGuard.check(repo)).containsExactlyInAnyOrder(
                "TEST-CONDITION-ISOLATION-02: tracked academy.local.properties: academy.local.properties",
                "TEST-CONDITION-ISOLATION-02: tracked academy.local.properties: academy-core/academy.local.properties",
                "TEST-CONDITION-ISOLATION-02: tracked file under .kalinka/: .kalinka/profiles/default/notes.txt",
                "TEST-CONDITION-ISOLATION-02: tracked file under .kalinka/: docs/.kalinka/x.md",
                "TEST-CONDITION-ISOLATION-02: tracked file under .kalinka/: courses/.KaLinka/y.md");
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-02")
    void untrackedFilesAreIgnored() throws Exception {
        trackedRepo("README.md");
        Files.writeString(repo.resolve("academy.local.properties"), "academy.home=target/dev");
        Files.writeString(repo.resolve("events.jsonl"), "{}");

        assertThat(IsolationGuard.check(repo)).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-01")
    void theRealRepositoryTracksNoDataFiles() {
        List<String> violations = IsolationGuard.check(RepoRoot.find());

        assertThat(violations).as("tracked data files in the repository").isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-01")
    void gitIsFoundOnPathAsAnAbsolutePath(@TempDir Path bin) throws IOException {
        Path fake = fakeExecutable(bin, "git");
        String path = String.join(File.pathSeparator, "", bin.resolve("missing").toString(), bin.toString());

        Optional<Path> found = IsolationGuard.findOnPath("git", path, IsolationGuard.windows());

        assertThat(found).as("git on PATH %s", path).isPresent();
        assertThat(found.get()).isAbsolute().isEqualTo(fake.toAbsolutePath().normalize());
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-01")
    void aRelativePathEntryStillGivesAnAbsolutePath() throws IOException {
        Path relative = Path.of("target", "find-on-path-relative");
        fakeExecutable(relative, "git");

        Optional<Path> found = IsolationGuard.findOnPath("git", relative.toString(), IsolationGuard.windows());

        assertThat(found).isPresent();
        assertThat(found.get()).isAbsolute();
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-01")
    void noGitOnPathIsEmpty(@TempDir Path bin) {
        assertThat(IsolationGuard.findOnPath("git", bin.toString(), IsolationGuard.windows())).isEmpty();
        assertThat(IsolationGuard.findOnPath("git", "", IsolationGuard.windows())).isEmpty();
        assertThat(IsolationGuard.findOnPath("git", null, IsolationGuard.windows())).isEmpty();
    }

    @Test
    @TestCase("TEST-CONDITION-ISOLATION-01")
    void theRealGitIsFoundAsAnAbsolutePath() {
        Optional<Path> found = IsolationGuard.findOnPath("git", System.getenv("PATH"), IsolationGuard.windows());

        assertThat(found).as("git on this machine's PATH").isPresent();
        assertThat(found.get()).isAbsolute();
    }

    /** An empty file named like the program ({@code name.exe} on Windows), executable where that applies. */
    static Path fakeExecutable(Path folder, String name) throws IOException {
        Files.createDirectories(folder);
        Path file = folder.resolve(IsolationGuard.windows() ? name + ".exe" : name);
        Files.writeString(file, "");
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
        return file;
    }

    /** A throwaway git repository in {@code repo} with these files added to the index. */
    private void trackedRepo(String... paths) throws IOException, InterruptedException {
        git("init", "-q");
        for (String path : paths) {
            Path file = repo.resolve(path);
            Files.createDirectories(file.getParent());
            Files.writeString(file, "x");
        }
        git("add", "-A");
    }

    private void git(String... args) throws IOException, InterruptedException {
        String[] command = new String[args.length + 1];
        command[0] = IsolationGuard.findOnPath("git", System.getenv("PATH"), IsolationGuard.windows())
                .orElseThrow().toString();
        System.arraycopy(args, 0, command, 1, args.length);
        Process process = new ProcessBuilder(command).directory(repo.toFile()).redirectErrorStream(true).start();
        String out = new String(process.getInputStream().readAllBytes());
        assertThat(process.waitFor()).as("git %s: %s", String.join(" ", args), out).isZero();
    }
}
