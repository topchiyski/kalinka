package academy.testkit;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The isolation guard (TEST-CONDITION-ISOLATION-01, TEST-CONDITION-ISOLATION-02; technical design
 * section 7; TEST-DECISION-08). Reads the tracked files of a repository with {@code git ls-files}
 * and reports every file that must never be tracked: a *.jsonl outside the two fixture folders, an
 * academy.local.properties, or anything under the data folder .kalinka (matched in any letter case).
 */
final class IsolationGuard {

    /** Data folder names that must never be tracked. */
    static final List<String> DATA_FOLDERS = List.of(".kalinka");

    /** The only folders where a tracked *.jsonl is allowed (docs/testing/test-data.md#fixtures). */
    static final String TESTKIT_FIXTURES = "academy-testkit/src/main/resources/fixtures/logs/";
    /** Read as {@code <one folder>/src/test/resources/fixtures/}: the glob's * is one path segment. */
    static final String MODULE_TEST_FIXTURES = "/src/test/resources/fixtures/";

    private IsolationGuard() {
    }

    /** Violations in the repository at {@code repoRoot}; empty when the guard passes. */
    static List<String> check(Path repoRoot) {
        return check(trackedFiles(repoRoot));
    }

    /** Violations among these repository-relative paths (forward slashes). */
    static List<String> check(List<String> trackedPaths) {
        List<String> violations = new ArrayList<>();
        for (String path : trackedPaths) {
            String lower = path.toLowerCase(Locale.ROOT);
            String fileName = lower.substring(lower.lastIndexOf('/') + 1);
            if (lower.endsWith(".jsonl") && !inFixtureFolder(path)) {
                violations.add("TEST-CONDITION-ISOLATION-01: tracked event log outside the fixture folders: " + path);
            }
            if (fileName.equals("academy.local.properties")) {
                violations.add("TEST-CONDITION-ISOLATION-02: tracked academy.local.properties: " + path);
            }
            List<String> segments = Arrays.asList(lower.split("/"));
            for (String folder : DATA_FOLDERS) {
                if (segments.contains(folder)) {
                    violations.add("TEST-CONDITION-ISOLATION-02: tracked file under " + folder + "/: " + path);
                }
            }
        }
        return violations;
    }

    static boolean inFixtureFolder(String path) {
        if (path.startsWith(TESTKIT_FIXTURES)) {
            return true;
        }
        int at = path.indexOf(MODULE_TEST_FIXTURES);
        // Exactly one folder before /src/test/resources/fixtures/, and it is not empty.
        return at > 0 && path.lastIndexOf('/', at - 1) < 0;
    }

    static List<String> trackedFiles(Path repoRoot) {
        Path git = findOnPath("git", System.getenv("PATH"), windows())
                .orElseThrow(() -> new IllegalStateException("git is not on PATH; the isolation guard needs it"));
        ProcessBuilder pb = new ProcessBuilder(git.toString(), "-c", "core.quotepath=off", "ls-files", "-z")
                .directory(repoRoot.toFile())
                .redirectErrorStream(true);
        try {
            Process process = pb.start();
            byte[] out;
            try (InputStream in = process.getInputStream()) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                in.transferTo(buffer);
                out = buffer.toByteArray();
            }
            int exit = process.waitFor();
            String text = new String(out, StandardCharsets.UTF_8);
            if (exit != 0) {
                throw new IllegalStateException("git ls-files failed in " + repoRoot + " (exit " + exit + "): " + text);
            }
            return Arrays.stream(text.split("\0")).filter(path -> !path.isEmpty()).toList();
        } catch (IOException failure) {
            throw new UncheckedIOException("Could not run git ls-files in " + repoRoot, failure);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    /**
     * The absolute path of the first executable called {@code name} ({@code name.exe} on Windows) in
     * the folders of {@code pathVariable}, or empty. The caller runs that absolute path, so the program
     * that runs is the file checked here; a relative PATH entry resolves against the working directory.
     */
    static Optional<Path> findOnPath(String name, String pathVariable, boolean windows) {
        if (pathVariable == null || pathVariable.isBlank()) {
            return Optional.empty();
        }
        String fileName = windows ? name + ".exe" : name;
        for (String folder : pathVariable.split(File.pathSeparator)) {
            if (folder.isBlank()) {
                continue;
            }
            try {
                Path candidate = Path.of(folder.strip()).resolve(fileName);
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                    return Optional.of(candidate.toAbsolutePath().normalize());
                }
            } catch (InvalidPathException _) {
                // A malformed PATH entry is skipped, as the shell does.
            }
        }
        return Optional.empty();
    }

    static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }
}
