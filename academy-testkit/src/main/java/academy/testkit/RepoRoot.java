package academy.testkit;

import java.nio.file.Files;
import java.nio.file.Path;

/** Finds the repository root: the first folder, from the working directory up, that contains .mvn. */
public final class RepoRoot {

    private RepoRoot() {
    }

    /** The root; it fails when no folder above the working directory contains .mvn. */
    public static Path find() {
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        for (Path folder = dir; folder != null; folder = folder.getParent()) {
            if (Files.isDirectory(folder.resolve(".mvn"))) {
                return folder;
            }
        }
        throw new IllegalStateException("No folder containing .mvn above " + dir);
    }
}
