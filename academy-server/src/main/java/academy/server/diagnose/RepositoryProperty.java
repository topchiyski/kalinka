package academy.server.diagnose;

import academy.core.home.AcademyHomeResolver;
import academy.server.catalog.CatalogConfig;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * Finds the Kalinka clone for the diagnose command from the system property {@code academy.repository}, which the
 * launcher sets, and from nothing else: never from the working folder, so a command run from another folder reads
 * nothing there.
 */
public final class RepositoryProperty {

    private RepositoryProperty() {
    }

    /**
     * The property's value as a path, the way the lesson catalog reads it; empty when the value is unset, blank or
     * not a path. A test keeps it equal to the course folder's lookup for a set value.
     */
    public static Optional<Path> start(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Path.of(value.strip()));
        } catch (InvalidPathException notAPath) {
            return Optional.empty();
        }
    }

    /** The clone: the nearest folder with a .mvn folder, from the property's path up; empty without one. */
    static Optional<Path> clone(UnaryOperator<String> systemProperty) {
        return start(systemProperty.apply(CatalogConfig.REPOSITORY))
                .flatMap(start -> AcademyHomeResolver.findRepoRoot(start.toAbsolutePath().normalize()));
    }
}
