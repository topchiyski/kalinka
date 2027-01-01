package academy.server.ide;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Where an installer puts an IDE's program: a root folder, and the folders below it, split at "/". A folder that
 * ends in "*" matches every folder whose name starts with the rest, newest name first, so "IntelliJ IDEA*" finds
 * "IntelliJ IDEA 2026.3.1".
 *
 * @param root  the root folder: a fixed folder starting with "/", such as /opt, or the environment variable that
 *              names one, such as the one for local application data
 * @param below the folders and the program file below the root
 */
record InstallPlace(String root, String below) {

    private static final String ANY_ENDING = "*";

    InstallPlace {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(below, "below");
    }

    /** Every program file this place holds under {@code rootFolder}, as found on disk now. */
    List<Path> programsUnder(Path rootFolder) {
        List<Path> folders = List.of(rootFolder);
        for (String part : below.split("/")) {
            folders = part.endsWith(ANY_ENDING) ? foldersStartingWith(folders, part.substring(0, part.length() - 1))
                    : folders.stream().map(folder -> folder.resolve(part)).toList();
        }
        return folders.stream().filter(Files::isRegularFile).toList();
    }

    private static List<Path> foldersStartingWith(List<Path> parents, String start) {
        List<Path> found = new ArrayList<>();
        for (Path parent : parents) {
            found.addAll(childFoldersStartingWith(parent, start));
        }
        return found;
    }

    private static List<Path> childFoldersStartingWith(Path parent, String start) {
        if (!Files.isDirectory(parent)) {
            return List.of();
        }
        List<Path> children = new ArrayList<>();
        try (DirectoryStream<Path> matching = Files.newDirectoryStream(parent,
                child -> Files.isDirectory(child) && child.getFileName().toString().startsWith(start))) {
            matching.forEach(children::add);
        } catch (IOException unreadable) {
            // A folder this user cannot list holds no IDE this server can start.
            return List.of();
        }
        children.sort(Comparator.comparing((Path child) -> child.getFileName().toString()).reversed());
        return children;
    }
}
