package academy.testkit.coderules;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The folders the repository's ignore files name, so that the Java rules never read a folder that is not part of
 * the repository. Only plain folder lines count: a name ending in a slash, with no wildcard and no negation.
 */
record IgnoredFolders(Set<String> names, Set<String> pathsFromRoot) {

    // Git reads both: the shared ignore file, and the one each clone keeps for itself.
    private static final List<String> IGNORE_FILES = List.of(".gitignore", ".git/info/exclude");

    /** The folders named by the ignore files under this root; none when the root has no ignore file. */
    static IgnoredFolders under(Path root) {
        Set<String> names = new HashSet<>();
        Set<String> pathsFromRoot = new HashSet<>();
        for (String ignoreFile : IGNORE_FILES) {
            for (String line : linesOf(root.resolve(ignoreFile))) {
                String entry = line.strip();
                if (!isPlainFolder(entry)) {
                    continue;
                }
                String folder = entry.substring(0, entry.length() - 1);
                // A slash at the start or in the middle ties the entry to the root, as git reads it.
                if (folder.contains("/")) {
                    pathsFromRoot.add(folder.startsWith("/") ? folder.substring(1) : folder);
                } else {
                    names.add(folder);
                }
            }
        }
        return new IgnoredFolders(Set.copyOf(names), Set.copyOf(pathsFromRoot));
    }

    /** True when the folder, given by its name and its path from the root, is one the ignore files name. */
    boolean contains(String name, String pathFromRoot) {
        return names.contains(name) || pathsFromRoot.contains(pathFromRoot);
    }

    private static boolean isPlainFolder(String entry) {
        return entry.endsWith("/") && entry.length() > 1 && !entry.startsWith("#") && !entry.startsWith("!")
                && entry.chars().noneMatch(character -> character == '*' || character == '?' || character == '[');
    }

    private static List<String> linesOf(Path ignoreFile) {
        if (!Files.isRegularFile(ignoreFile)) {
            return List.of();
        }
        try {
            return Files.readAllLines(ignoreFile);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read " + ignoreFile, failure);
        }
    }
}
