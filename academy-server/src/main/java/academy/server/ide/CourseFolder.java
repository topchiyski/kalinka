package academy.server.ide;

import academy.core.home.AcademyHomeResolver;
import academy.server.catalog.CatalogConfig;
import academy.server.catalog.LessonCatalog;
import org.springframework.core.env.Environment;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Finds a course's folder in the clone the lesson catalog was read from: the one folder under courses/ whose
 * lessons/ folder holds a file for every lesson the catalog lists for that course ID.
 */
public final class CourseFolder {

    private final Optional<Path> clone;
    private final LessonCatalog catalog;

    CourseFolder(Path start, LessonCatalog catalog) {
        this.clone = AcademyHomeResolver.findRepoRoot(start.toAbsolutePath().normalize());
        this.catalog = catalog;
    }

    /**
     * Where the catalog starts looking for the clone: {@code academy.repository} when it is a path, otherwise the
     * working folder. A copy of the catalog's own lookup, which is private to it; a test keeps the two equal.
     */
    static Path start(Environment environment) {
        Path workingFolder = Path.of(System.getProperty("user.dir"));
        String repository = environment.getProperty(CatalogConfig.REPOSITORY, "");
        if (repository.isBlank()) {
            return workingFolder;
        }
        try {
            return Path.of(repository.strip());
        } catch (InvalidPathException invalid) {
            // The catalog already warned about this value when it was read.
            return workingFolder;
        }
    }

    /** The folder of {@code course}; empty when the catalog does not know it or not exactly one folder matches. */
    public Optional<Path> folderOf(String course) {
        List<String> lessonFiles = catalog.lessons().stream()
                .filter(lesson -> lesson.course().equals(course))
                .map(lesson -> lesson.id().substring(lesson.id().lastIndexOf('/') + 1) + ".md")
                .toList();
        if (lessonFiles.isEmpty() || clone.isEmpty()) {
            return Optional.empty();
        }
        List<Path> matching = courseFolders(clone.get()).stream()
                .filter(folder -> lessonFiles.stream()
                        .allMatch(name -> Files.isRegularFile(folder.resolve("lessons").resolve(name))))
                .toList();
        return matching.size() == 1 ? Optional.of(matching.getFirst()) : Optional.empty();
    }

    private static List<Path> courseFolders(Path clone) {
        List<Path> folders = new ArrayList<>();
        try (DirectoryStream<Path> courses = Files.newDirectoryStream(clone.resolve("courses"), Files::isDirectory)) {
            courses.forEach(folders::add);
        } catch (IOException unreadable) {
            // A clone with no readable courses folder has no course to open a file in.
            return List.of();
        }
        return folders;
    }
}
